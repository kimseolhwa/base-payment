# Base Payment

[![CI](https://github.com/kimseolhwa/base-payment/actions/workflows/ci.yml/badge.svg)](https://github.com/kimseolhwa/base-payment/actions/workflows/ci.yml)
[![Security](https://github.com/kimseolhwa/base-payment/actions/workflows/security.yml/badge.svg)](https://github.com/kimseolhwa/base-payment/actions/workflows/security.yml)

## 프로젝트 소개

결제 서비스 개발 및 운영 경험을 바탕으로 결제 조회, 인증, 승인, 결과 통지 흐름을 구현한 개인 프로젝트입니다.

중복 결제 요청, 외부 시스템 장애, 트랜잭션 정합성처럼 결제 처리 중 발생할 수 있는 상황을 중심으로 구성했습니다. 실제 PG 승인은 모의 처리하며, H2와 Docker Redis를 이용해 로컬에서 실행할 수 있습니다.

실제 카드나 운영 자격 증명을 사용해서는 안 되며 상용 PG 연동, 운영 KMS, 규정 준수 체계는 포함하지 않습니다.

## 주요 기능

- Redis TTL 기반 결제 세션 발급과 Thymeleaf 결제창
- 결제 원장과 통지 Outbox의 단일 DB 트랜잭션 저장
- DB 커밋 이후 결제 세션 삭제와 롤백 시 세션 유지
- HMAC 요청 지문과 소유권 토큰을 이용한 Redis 멱등성 처리
- AES-GCM 카드번호 암호화 저장과 조회 응답 마스킹
- Outbox lease, 재시도 스케줄러, Circuit Breaker 기반 결과 통지
- API 키 해시 인증과 가맹점별 리소스 접근 검증
- IP·URI 기준 처리율 제한과 요청·응답 민감정보 마스킹
- MDC `trace_id`와 AOP를 이용한 Controller·MyBatis Mapper 실행 시간 기록

## 기술 스택

- Java 21, Spring Boot 4.2.1, Gradle 8.14.9
- Spring Framework 7.1.1, Spring Security 7.2.1, Tomcat 11.0.30, Jackson 3.1.9
- Spring MVC, Validation, AOP, Thymeleaf, Spring Data Redis 4.2.1, Lettuce 7.8.0
- MyBatis Spring Boot Starter 4.1.0, H2 2.5.252(local)
- MySQL Connector/J 26.10.0 및 연결 설정만 포함; 스키마 마이그레이션과 MySQL 통합 테스트는 미구현
- Redis 8.12.2, Bucket4j 8.10.1, Testcontainers 2.0.5
- Springdoc OpenAPI 3.3.1, Resilience4j 2.4.0
- OWASP Dependency Check 13.1.0
- JUnit 5, Mockito, AssertJ

## 프로젝트 구조

```text
src/main/java/com/github/shkim/base/
├── cert/       결제 세션, 결제창, 승인
├── inquiry/    결제 내역 조회
├── noti/       Transactional Outbox와 결과 통지
└── common/     인증, 멱등성, 필터, 설정, 공통 예외

src/main/resources/
├── db/         프로파일별 DB 설정과 H2 초기 데이터
├── mapper/     MyBatis SQL
└── templates/  결제창과 오류 화면
```

## 주요 결제 처리 흐름

```mermaid
sequenceDiagram
    participant M as 가맹점
    participant API as Base Payment
    participant R as Redis
    participant DB as H2(local)
    participant N as 통지 수신 서버

    M->>API: 결제 세션 요청
    API->>R: 세션 저장(TTL 5분)
    API-->>M: sessionId
    M->>API: 승인 요청 + Idempotency-Key
    API->>R: PROCESSING 선점
    API->>DB: 결제 원장 + Outbox 저장
    DB-->>API: Commit
    API->>R: 결제 세션 삭제
    API->>R: COMPLETED 응답 저장
    API-->>M: 승인 결과
    API->>N: 커밋 이후 비동기 통지
    API->>DB: SUCCESS 또는 FAILED 반영
```

결제 원장과 Outbox는 같은 트랜잭션에 저장합니다. Redis 세션은 DB 커밋이 끝난 뒤 삭제하므로 DB가 롤백되면 다시 승인할 수 있습니다. 통지는 at-least-once 방식이며 자세한 동작과 제약은 [설계 문서](docs/DESIGN.md)에 설명합니다.

## 실행 방법

### 요구 사항

- JDK 21
- macOS 또는 Linux
- Docker Engine과 Docker Compose
- `localhost:6379` 포트를 사용할 수 있어야 함

```bash
./gradlew clean test
docker compose up -d redis
./gradlew bootRun --args='--spring.profiles.active=local'
```

통합 테스트는 Docker를 사용해 Compose와 같은 Redis 이미지를 Testcontainers로 기동합니다. 로컬 애플리케이션을 실행할 때는 Compose Redis를 먼저 시작하며, local 프로파일은 H2와 Compose Redis를 사용합니다. Swagger UI는 `http://localhost:8080/swagger-ui.html`에서 확인할 수 있습니다.

Redis를 중지할 때는 다음 명령을 사용합니다.

```bash
docker compose stop redis
```

`/health`는 L4 상태 전환을 모의하기 위해 프로젝트 루트의 `l4check.txt`가 없으면 `503 MAINTENANCE`를 반환합니다. 정상 상태 확인은 다음과 같이 파일을 만든 뒤 수행합니다.

```bash
touch l4check.txt
curl -i http://localhost:8080/health
```

확인 후 생성한 `l4check.txt`는 삭제해도 됩니다.

## API 테스트 방법

local 데모 API 키는 `sec_test_abc123`입니다. 공개된 테스트 값이므로 다른 환경에서 사용하지 않습니다. 전체 실행 예시는 [api-test.http](api-test.http)에 있습니다.

### 결제 세션 발급

```http
POST /api/v1/cert/session
Authorization: Bearer sec_test_abc123
Content-Type: application/json

{
  "merchantId": "TEST_M001",
  "orderId": "LOCAL-ORDER-001",
  "amount": 15000,
  "productName": "로컬 테스트 상품",
  "returnUrl": "http://localhost:3000/callback"
}
```

```json
{
  "resCd": "0000",
  "resMsg": "Processed successfully.",
  "data": "발급된-sessionId"
}
```

발급된 세션으로 `http://localhost:8080/cert/payment?sessionId={sessionId}`에 접속하면 결제창을 확인할 수 있습니다. 승인 API는 결제창에서 `application/x-www-form-urlencoded` 형식으로 호출하며 `Idempotency-Key`는 세션 ID와 같아야 합니다.

### 결제 내역 조회

```http
POST /api/v1/inquiry/payment
Authorization: Bearer sec_test_abc123
Content-Type: application/json

{
  "merchantId": "TEST_M001",
  "orderId": "ORD202603230001"
}
```

조회 응답의 카드번호는 원문이 아닌 `1234**1234`와 같은 마스킹 값으로 반환됩니다.

## 관련 문서와 구현 범위

- [설계](docs/DESIGN.md): 승인 트랜잭션, 멱등성, Outbox와 장애 대응
- [보안](docs/SECURITY.md): 인증, 암호화, 로그 마스킹과 데모 환경의 제약
- [TODO](docs/TODO.md): 아직 구현하지 않은 후속 개선 사항

현재 검증된 실행 범위는 local 프로파일의 H2입니다. MySQL 드라이버와 연결 설정은 있으나 스키마 마이그레이션은 제공하지 않습니다.

외부 PG와 KMS는 실제 연동하지 않습니다. 외부 통지 endpoint는 서버 설정으로만 지정하며 local 기본 주소는 실패 흐름을 확인하기 위한 로컬 주소입니다.
