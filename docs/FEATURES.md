# 기능 명세 및 구현 상태

이 문서는 현재 소스 코드를 기준으로 기능의 구현 범위와 제약을 구분합니다.

상태 정의:

- **구현**: 로컬 코드에서 핵심 흐름을 수행할 수 있음
- **부분 구현**: 구조 또는 일부 흐름은 있으나 운영 사용에 필요한 핵심 요소가 빠져 있음
- **미구현**: 문서 또는 계획만 존재함

## 1. 결제 조회 (`inquiry`)

| 기능 | 상태 | 현재 동작 / 제약 |
| --- | --- | --- |
| 결제 단건 조회 | 구현 | `merchantId`, `orderId`로 `payment_history` 조회 |
| 입력값 검증 | 구현 | `@Valid`, `@NotBlank` 적용 |
| 미조회 예외 응답 | 구현 | `DataNotFoundException`을 공통 JSON 오류로 변환 |
| 카드번호 복호화 | 부분 구현 | `payment` 키셋과 `CryptoUtils` 예시 로직 사용. 실제 암호 알고리즘은 미구현 |
| 조회 캐시 | 미구현 | 무효화 정책이 없어 적용하지 않음 |

### API

`POST /api/v1/inquiry/payment`

```json
{
  "merchantId": "TEST_M001",
  "orderId": "ORD202603230001"
}
```

## 2. 결제 결과 통지 (`noti`)

| 기능 | 상태 | 현재 동작 / 제약 |
| --- | --- | --- |
| 발송 이력 저장 | 구현 | `noti_history`에 요청 정보를 저장 |
| 외부 HTTP 호출 | 부분 구현 | `localhost:9999`의 실패용 엔드포인트로 고정 |
| Circuit Breaker | 구현 | `externalApi` 인스턴스와 fallback 적용 |
| 트랜잭션 분리 | 미구현 | `processAndSendNoti()`의 트랜잭션에 DB 저장과 외부 호출이 함께 포함됨 |
| 재시도·지연 발송 | 미구현 | fallback 문자열만 반환하며 큐 또는 재처리 저장소 없음 |

### API

`POST /api/v1/noti/send`

## 3. 결제 인증·승인 (`cert`)

| 기능 | 상태 | 현재 동작 / 제약 |
| --- | --- | --- |
| 결제 세션 발급 | 구현 | 요청을 Redis에 저장, TTL 5분 설정 |
| 결제창 렌더링 | 구현 | 세션을 조회해 Thymeleaf 폼 렌더링 |
| 카드 입력값 검증 | 부분 구현 | 필수값만 확인하며 형식·유효성 검증은 없음 |
| PG 승인 | 미구현 | 시간 기반 모의 승인번호만 생성 |
| 결제 승인 폼 바인딩 | 구현 | form-urlencoded 파라미터 파싱 후 요청 캐싱을 적용해 `@ModelAttribute` 바인딩 지원 |
| 결제 원장 저장 | 구현 | `payment` 키셋 기반 모의 암호화 후 MyBatis INSERT 수행 |
| 승인 후 세션 삭제 | 구현 | 원장 저장 이후 Redis 세션 삭제 |
| 결과 통지 | 부분 구현 | 공용 스레드 풀의 `CompletableFuture` 사용. 전달 보장·재시도 없음 |

### API / View

- `POST /api/v1/cert/session`: 결제 세션 발급
- `GET /cert/payment?sessionId={sessionId}`: 결제창 렌더링
- `POST /api/v1/cert/approve`: 폼 기반 승인 요청

## 4. 공통 인프라

| 기능 | 상태 | 현재 동작 / 제약 |
| --- | --- | --- |
| API 인증 | 부분 구현 | `/api/**`에 고정 Bearer 키 비교. 승인 API는 예외 처리 |
| 인가 | 미구현 | 역할·가맹점별 리소스 권한 검사 없음 |
| 중복 요청 잠금 | 부분 구현 | `Idempotency-Key` 기반 Redis 잠금. 실행 종료 후 잠금을 삭제하므로 완료 요청 재호출 방지는 하지 않음 |
| 처리율 제한 | 구현 | 조회·통지 API에 IP/URI별 초당 10건 적용 |
| 요청 추적 | 구현 | `trace_id` 생성 및 MDC 저장, 응답 헤더 전달 |
| 민감정보 마스킹 | 부분 구현 | 승인 폼의 `cardNo`, `expiry`, `pwd2Digit` 마스킹 및 MyBatis 파라미터 로그 차단. 전체 필드 정책은 추가 확장 필요 |
| XSS 대응 | 부분 구현 | 파라미터·헤더 정제와 JSON 문자 이스케이프 적용. JSON 요청 본문 정제 범위는 별도 검증 필요 |
| 보안 헤더 | 구현 | 공통 필터에서 응답 헤더 설정 |
| OpenAPI | 구현 | local에서만 활성화, 운영 기본 비활성화 |
| L4 헬스체크 | 구현 | 파일 존재와 DB 연결을 함께 확인 |
| KMS | 미구현 | 설정과 로더 구조만 있으며 실제 HTTP 호출·암호화 알고리즘은 모의 구현 |
| 로컬 DB/Redis | 구현 | H2 및 Embedded Redis 구성 |

## 5. 테스트 현황

| 대상 | 상태 |
| --- | --- |
| `InquiryService` 정상 조회 | 테스트 1건 통과 |
| `NotiService` 정상 처리 | 테스트 1건 통과 |
| `MaskingUtil` 승인 폼·Map 마스킹 | 테스트 2건 통과 |
| 예외·검증 분기 | 미구현 |
| Controller / Security Filter | 미구현 |
| Redis 멱등성 / Rate Limit | 미구현 |
| 결제 세션·승인 | 미구현 |
| 애플리케이션 기동 통합 테스트 | 미구현 |

2026-12-23 Java 21 / Gradle Wrapper 8.7 기준 단위 테스트 4건이 모두 통과했습니다. 상세 후속 과제는 [TODO](TODO.md)에 갱신합니다.
