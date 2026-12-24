# Base Payment

[![CI](https://github.com/kimseolhwa/base-payment/actions/workflows/ci.yml/badge.svg)](https://github.com/kimseolhwa/base-payment/actions/workflows/ci.yml)
[![Security](https://github.com/kimseolhwa/base-payment/actions/workflows/security.yml/badge.svg)](https://github.com/kimseolhwa/base-payment/actions/workflows/security.yml)

Spring Boot로 결제 조회, 결과 통지, 결제창 세션·승인 흐름을 실습한 백엔드 포트폴리오 프로젝트입니다. 로컬 환경에서는 H2와 Embedded Redis를 사용해 별도 인프라 없이 주요 흐름을 확인할 수 있습니다.

> 이 저장소는 결제 시스템의 구조와 장애 대응 방식을 학습하기 위한 예제입니다. 실제 PG 연동, 운영용 키 관리, 완전한 인증·인가 및 결제 규정 준수를 포함한 상용 결제 시스템은 아닙니다.

## 구현 범위

| 영역 | 상태 | 내용 |
| --- | --- | --- |
| 결제 내역 조회 | 구현 | 가맹점·주문 ID 기반 MyBatis 조회, 요청 검증, 예외 응답 |
| 결제 결과 통지 | 부분 구현 | Transactional Outbox, 상태·오류 기록, 전용 Executor와 재시도 적용. 실제 수신 서버는 실패용 로컬 주소 사용 |
| 결제창 세션 | 구현 | Redis에 결제 정보 저장(TTL 5분), Thymeleaf 결제창 렌더링 |
| 결제 승인 | 데모 구현 | 폼 승인, 카드번호 AES-GCM 암호화, 원장 저장 및 결과 통지. 실제 PG 연동은 미구현 |
| 중복 요청 방지 | 구현 | 가맹점·API 범위의 Redis 처리 상태와 성공 응답을 저장해 동일 요청에 재사용 |
| API 인증 | 데모 구현 | 복수 API 키의 해시·만료·교체 유예·폐기 이력을 관리하고 요청 `merchantId` 소유권 검증 |
| 처리율 제한 | 구현 | 조회·통지 API에 IP/URI 기준 Redis Bucket4j 적용 |
| 운영 자동화 | 부분 구현 | 테스트·의존성·비밀정보 검사는 자동화. 배포, 운영 KMS와 모니터링 연동은 미구현 |

세부 상태와 제약은 [기능 명세](docs/FEATURES.md), 후속 작업은 [TODO](docs/TODO.md)에서 확인할 수 있습니다.

## 기술 스택

- Java 21, Spring Boot 3.2.4, Gradle
- Spring MVC, Validation, AOP, Security, Thymeleaf
- MyBatis, H2(local), MySQL(real 설정 예시), HikariCP
- Redis, Embedded Redis(local), Bucket4j
- Resilience4j Circuit Breaker
- JUnit 5, Mockito, AssertJ
- Springdoc OpenAPI, Logback

프론트엔드 애플리케이션은 이 저장소에 포함되어 있지 않습니다. 결제 화면은 Thymeleaf 템플릿으로 제공합니다.

## 구조

```text
src/main/java/com/github/shkim/base/
├── inquiry/   # 결제 내역 조회
├── noti/      # 결제 결과 통지 및 외부 호출
├── cert/      # 결제 세션, 결제창, 승인 흐름
└── common/    # 필터, 인터셉터, AOP, 설정, 공통 예외

src/main/resources/
├── db/        # 프로파일별 DB 설정과 H2 초기 데이터
├── mapper/    # MyBatis XML 매퍼
└── templates/ # 결제창 및 오류 페이지
```

## 로컬 실행

### 요구 사항

- JDK 21
- macOS 또는 Linux 권장(Embedded Redis 실행 환경)

저장소의 Gradle Wrapper를 사용합니다.

```bash
./gradlew test
./gradlew bootRun --args='--spring.profiles.active=local'
```

`local` 프로파일은 기본값이며 다음 항목을 사용합니다.

- H2 인메모리 DB 및 샘플 데이터
- Embedded Redis (`localhost:6379`)
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- 결제창: 세션 발급 후 `http://localhost:8080/cert/payment?sessionId={sessionId}`

이미 6379 포트에서 Redis를 사용 중이라면 포트 충돌 여부를 먼저 확인해야 합니다. `/health`는 프로젝트 루트의 `l4check.txt`가 없으면 의도적으로 503을 반환합니다.

## API 예시

로컬 데모용 Bearer 키는 `sec_test_abc123`입니다. 공개 저장소의 샘플 값이며 운영 자격 증명이 아닙니다. 전체 요청 예시는 [api-test.http](api-test.http)에 있습니다.

| Method | Path | 설명 |
| --- | --- | --- |
| POST | `/api/v1/inquiry/payment` | 결제 내역 조회 |
| POST | `/api/v1/noti/send` | 결제 결과 통지 시도 |
| POST | `/api/v1/cert/session` | 결제 세션 발급 |
| GET | `/cert/payment?sessionId=...` | 결제창 렌더링 |
| POST | `/api/v1/cert/approve` | 폼 기반 결제 승인(모의) |
| GET | `/health` | 파일·DB 상태 확인 |

## 테스트

2026-12-24 Java 21 / Gradle 8.7 기준 **단위·통합 테스트 50건이 모두 통과**했습니다. `--warning-mode all`에서도 deprecation 경고가 발생하지 않습니다. 가맹점 API 키 발급·교체·만료·폐기, AES-GCM 암복호화, 결제 세션·승인, Redis 멱등성 동시성, 통지 lease·재시도 한계, 신뢰 프록시, CORS, Circuit Breaker와 DB 장애 헬스체크를 검증합니다.

### 로컬 실행 확인 (2026-12-23)

| 항목 | 결과 |
| --- | --- |
| 애플리케이션 기동 | 성공 (Java 21 / Gradle Wrapper 8.7) |
| 결제 조회 API | 200 |
| 결제 세션 발급 | 200 |
| 결제창 렌더링 | 200 |
| 결제 승인 폼 | 200 — 원장과 통지 Outbox 저장, 비동기 전달 흐름 확인 |
| `/health` | 503 — `l4check.txt` 미생성에 따른 의도된 `MAINTENANCE` |

## 설계에서 확인할 수 있는 내용

- 요청 단위 `trace_id` 생성과 MDC 기반 로그 상관관계
- 요청/응답 로깅과 카드번호·유효기간·비밀번호 마스킹
- Authorization·API 키 마스킹과 신뢰 프록시 기반 클라이언트 IP 해석
- API 키 해시 조회와 인증 가맹점 리소스 소유권 검증
- 복수 API 키 발급, 만료, 교체 유예와 폐기 감사 이력
- AES-256-GCM 기반 카드번호 암복호화 경계
- 요청 지문을 포함한 Redis 멱등성 상태와 완료 응답 재사용
- 결제 원장과 함께 저장하는 Transactional Outbox 및 lease 기반 재시도
- Spring 관리 통지 Executor와 외부 호출용 커넥션 풀, Circuit Breaker
- API·View 예외 처리 분리
- Graceful shutdown, 보안 헤더, CORS, OpenAPI 프로파일 분리
- GitHub Actions 테스트, 의존성 검토, Gitleaks 및 Dependabot 자동화

## 알려진 제약

- 외부 PG, KMS, 가맹점 통지 서버는 실제 연동이 아닌 모의 구현입니다.
- 브라우저 승인 API는 API 키 인증 대신 서버에서 발급한 일회성 결제 세션과 동일한 멱등성 키를 검증합니다.
- 통지는 at-least-once 방식이므로 수신 서버도 주문 식별자 기반 멱등 처리가 필요합니다. 5회 실패한 건의 운영자 재처리는 미구현입니다.
- AES-GCM 암호화는 적용했지만 키 로더의 KMS 통신은 아직 local 모의 구현입니다.
- API 키 수명주기 서비스는 내부 관리 경계로만 제공하며, 관리자 인증이 필요한 발급·폐기 API는 노출하지 않습니다.

## 문서

- [기능 명세 및 구현 상태](docs/FEATURES.md)
- [우선순위별 TODO](docs/TODO.md)
- [공개 저장소 보안 점검](docs/SECURITY_REVIEW.md)
