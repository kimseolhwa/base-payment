# 설계

## 결제 세션과 승인

가맹점이 인증된 API로 주문 정보를 전달하면 Redis에 5분 TTL의 결제 세션을 저장하고 세션 ID를 반환합니다. 브라우저 결제창은 이 세션을 조회해 주문 정보를 표시하고 카드 입력값을 승인 API로 전송합니다.

승인 트랜잭션에서는 다음 작업을 수행합니다.

1. Redis에서 주문 세션 조회
2. 카드번호 AES-GCM 암호화
3. `payment_history` 결제 원장 저장
4. `noti_history`에 `PENDING` Outbox 저장

결제 원장과 Outbox는 하나의 DB 트랜잭션에 포함됩니다. `(merchant_id, order_id)` 기본 키가 동일 주문의 중복 승인을 최종적으로 차단합니다.

Redis 세션 삭제는 `TransactionSynchronization.afterCommit`에서 수행합니다. Outbox 저장이나 커밋이 실패하면 세션이 유지되고, 커밋 이후 Redis 삭제가 실패하더라도 이미 확정된 결제 결과는 변경하지 않습니다. 이 경우 세션은 TTL까지 남을 수 있지만 DB 기본 키가 중복 원장 저장을 막습니다.

실제 PG 승인 연동은 없으며 시간 기반 모의 승인번호를 생성합니다.

## Redis 멱등성

승인 요청의 멱등성 레코드는 `PROCESSING`, `COMPLETED` 상태로 관리합니다.

- 키 범위: 요청 주체, HTTP method, URI, `Idempotency-Key`
- 요청 지문: Form 파라미터 또는 정렬된 JSON 본문을 HMAC-SHA256으로 계산
- 처리 선점: Redis `SET NX`와 1분 TTL
- 완료 응답: HTTP 상태와 응답 본문을 24시간 저장

HMAC 키는 `IDEMPOTENCY_HMAC_KEY` 환경 변수로 주입하며 local 프로파일에만 공개 데모 키가 있습니다. 카드번호와 비밀번호 원문은 Redis에 저장하지 않고 HMAC 결과만 저장합니다.

JSON 본문은 Jackson 3으로 파싱한 뒤 객체 필드명을 정렬하고 정규화된 JSON을 HMAC 입력으로 사용합니다. 배열 순서는 유지됩니다. Jackson 2와 Jackson 3 간 직렬화 결과가 항상 같다고 보장하지 않으므로, 버전 전환 중 기존 처리 인스턴스와 혼합 운영하면 같은 JSON 요청의 지문이 달라질 수 있습니다. 현재 테스트는 Jackson 3에서의 정규화와 완료 응답 재현을 검증하며, 기존 Jackson 2 프로세스가 저장한 Redis 레코드와의 교차 버전 재현은 실제 데이터가 없어 확인하지 않았습니다. 전환 시에는 최대 멱등성 TTL(24시간) 동안 이전 인스턴스와 새 인스턴스의 혼합 처리를 피해야 합니다.

Redis 결제 세션과 멱등성 완료 응답은 JSON으로 저장합니다. Jackson 3은 기존 JSON 문법을 읽을 수 있지만 모든 값의 직렬화 표현이 버전 간 동일하다는 보장은 없습니다. 기존 레코드를 일괄 삭제하지 않으며 세션 TTL(5분), 멱등성 처리 TTL(1분), 완료 응답 TTL(24시간)이 지나도록 전환을 조율합니다.

각 `PROCESSING` 레코드는 무작위 소유권 토큰을 가집니다. 처리 실패 시 삭제하거나 `COMPLETED`로 전환할 때 Lua 스크립트가 현재 토큰을 비교합니다. 처리 TTL이 만료되어 다른 요청이 선점한 경우 이전 작업자는 새 상태를 삭제하거나 덮어쓸 수 없습니다.

DB 트랜잭션과 Redis 완료 응답 저장은 하나의 원자적 트랜잭션으로 묶을 수 없습니다. DB 커밋 뒤 Redis 저장이 실패하면 최초 요청에는 실제 승인 결과를 반환하지만 이후 같은 요청의 완료 응답 재현은 보장하지 않습니다. 재요청으로 원장 저장이 다시 시도되더라도 DB 기본 키가 중복 승인을 차단합니다.

## Transactional Outbox와 결과 통지

결제 승인과 함께 Outbox를 저장한 뒤 `AFTER_COMMIT` 이벤트 리스너가 Spring 관리 Executor에서 전달을 시작합니다. 외부 HTTP 호출은 DB 트랜잭션 밖에서 수행하고, 선점과 상태 갱신만 짧은 트랜잭션으로 처리합니다.

Outbox 상태는 `PENDING`, `SUCCESS`, `FAILED`이며 실패 횟수, 마지막 오류, 다음 시도 시각을 기록합니다. 실패 건은 스케줄러가 최대 5회까지 지수 지연으로 다시 처리합니다. 외부 endpoint는 `NOTIFICATION_ENDPOINT` 환경 변수로 설정하며 요청 데이터로 변경할 수 없습니다.

작업자가 Outbox를 선점하면 만료 시각과 `lease_token`을 함께 저장합니다. 성공·실패 상태는 같은 토큰을 가진 작업자만 갱신할 수 있으므로 lease 만료 후 재선점된 작업을 이전 작업자가 덮어쓰지 못합니다.

외부 서버 호출 성공 후 DB 상태 반영이 실패하거나 lease가 만료되면 같은 통지가 다시 전달될 수 있습니다. 현재 구조는 at-least-once 전달이며, 통지 수신 서버는 주문 ID 등으로 중복 요청을 처리해야 합니다. exactly-once 전달은 보장하지 않습니다.

## Circuit Breaker와 장애 대응

외부 통지 호출은 Resilience4j Circuit Breaker로 연속 장애를 격리합니다. 실패는 Outbox에 기록되고 스케줄러가 다음 시도 시각 이후 다시 전달합니다. Circuit Breaker는 외부 호출 자체를 보호하며 Outbox의 영속 재시도를 대신하지 않습니다.

Redis 장애가 발생하면 새 세션 발급, 세션 조회, 멱등성 응답 재현이 제한됩니다. 결제 승인 결과가 DB에 커밋된 이후의 Redis 장애는 원장과 Outbox를 롤백하지 않습니다.

## 요청 추적과 실행 시간 로그

HTTP Logging Filter는 요청마다 `trace_id`를 MDC에 저장하고 요청·응답 경계의 상태와 전체 처리 시간을 기록합니다. 카드정보, 결제 세션 ID와 인증정보는 마스킹하며 Tomcat access log에는 쿼리 문자열을 남기지 않습니다.

`PerformanceLoggingAspect`는 Filter와 역할을 분리해 Controller와 MyBatis Mapper 메서드의 실행 시간을 `System.nanoTime()`으로 측정합니다. 성공, 지연, 예외 상태와 메서드 이름만 기록하고 요청 인자와 반환값은 출력하지 않습니다. 요청 스레드 안에서 발생한 로그는 Logback의 MDC 패턴을 통해 같은 `trace_id`로 연결됩니다. AOP는 예외를 기록한 뒤 원본 예외를 그대로 다시 던집니다.

지연 기준은 `PERFORMANCE_LOG_SLOW_THRESHOLD_MS`, 로그 최소 레벨은 `PERFORMANCE_LOG_LEVEL` 환경 변수로 조정할 수 있습니다. Mapper 실행 로그는 `SQL_TRACE_LOGGER`를 통해 별도 SQL 로그 파일에도 기록합니다.

## 기술 선택과 제약

- H2와 Docker Redis: 애플리케이션 로컬 실행용 데이터 저장소 구성
- Testcontainers: 통합 테스트 클래스마다 동적 포트의 Redis 컨테이너를 제공해 로컬 Redis 상태와 분리
- MySQL: 드라이버와 연결 프로파일만 제공하며 현재 스키마 마이그레이션은 미구현
- MyBatis: 결제 원장과 Outbox의 SQL 및 갱신 조건을 명시적으로 관리
- MyBatis Spring Boot Starter 4.1.0은 upstream 기준 Boot 4.1 호환 릴리스이며, Boot 4.2 지원은 현재 upstream `master`에만 명시되어 있습니다. 이 프로젝트에서는 Boot 4.2.1에서 테스트와 local 기동을 확인했지만, upstream의 4.2 전용 안정 릴리스가 아닙니다.
- AES-GCM: 카드번호 암호화 경계를 구현하되 실제 KMS 키 관리는 모의 처리
- Spring Executor: 애플리케이션 생명주기 안에서 비동기 통지 작업 관리
- Redis Lua: 별도 분산 락 프레임워크 없이 소유권을 원자적으로 확인

로컬과 통합 테스트는 `redis:8.12.2-trixie` 이미지를 공유합니다. 애플리케이션의 Redis 연결은 Spring Boot connection details를 사용해 Testcontainers가 할당한 포트와 Bucket4j Lettuce 연결을 함께 구성합니다.

실제 PG 전문, 정산, 취소, 부분 취소, 운영 KMS와 수신자별 통지 URL 관리는 구현 범위에 포함하지 않습니다.
