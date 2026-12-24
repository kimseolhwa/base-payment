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
| 카드번호 암복호화 | 구현 | `CryptoService` 경계와 AES-256-GCM 적용, 매 암호화 시 랜덤 IV 사용 |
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
| Transactional Outbox | 구현 | 결제 승인 트랜잭션에 `PENDING` 통지를 함께 저장하고 커밋 이후 전달 |
| 상태·오류 기록 | 구현 | `PENDING`, `SUCCESS`, `FAILED`, 실패 횟수, 마지막 오류와 다음 시도 시각 저장 |
| 외부 HTTP 호출 | 부분 구현 | `localhost:9999`의 실패용 엔드포인트로 고정 |
| Circuit Breaker | 구현 | `externalApi` 인스턴스로 실패를 집계하고 fallback을 추적 가능한 전달 실패로 변환 |
| 트랜잭션 분리 | 구현 | Outbox 선점·상태 갱신만 짧은 트랜잭션으로 처리하고 외부 HTTP 호출은 트랜잭션 밖에서 수행 |
| 비동기 전달 | 구현 | Spring 관리 `notificationExecutor`와 커밋 이후 이벤트 리스너 사용 |
| 재시도·지연 발송 | 구현 | lease 선점, 최대 5회 지수 백오프, 스케줄러 배치 재처리 적용 |

### API

`POST /api/v1/noti/send`

## 3. 결제 인증·승인 (`cert`)

| 기능 | 상태 | 현재 동작 / 제약 |
| --- | --- | --- |
| 결제 세션 발급 | 구현 | 요청을 Redis에 저장, TTL 5분 설정 |
| 결제창 렌더링 | 구현 | 세션을 조회해 Thymeleaf 폼 렌더링 |
| 카드 입력값 검증 | 구현 | 카드번호, MMYY 유효기간, 비밀번호 앞 2자리 형식 검증 |
| PG 승인 | 미구현 | 시간 기반 모의 승인번호만 생성 |
| 결제 승인 폼 바인딩 | 구현 | form-urlencoded 파라미터 파싱 후 요청 캐싱을 적용해 `@ModelAttribute` 바인딩 지원 |
| 결제 원장 저장 | 구현 | `payment` 키셋 기반 AES-256-GCM 암호화 후 MyBatis INSERT 수행 |
| 승인 후 세션 삭제 | 구현 | 원장 저장 이후 Redis 세션 삭제 |
| 결과 통지 | 구현 | 승인 원장과 `PENDING` Outbox를 같은 트랜잭션에 저장하고 커밋 이후 비동기 전달 |

### API / View

- `POST /api/v1/cert/session`: 결제 세션 발급
- `GET /cert/payment?sessionId={sessionId}`: 결제창 렌더링
- `POST /api/v1/cert/approve`: 폼 기반 승인 요청

## 4. 공통 인프라

| 기능 | 상태 | 현재 동작 / 제약 |
| --- | --- | --- |
| API 인증 | 구현 | `merchant_api_key`의 SHA-256 해시와 유효 상태를 조회하고 Security Context 구성 |
| 가맹점 인가 | 구현 | 인증 가맹점과 조회·통지·세션 요청의 `merchantId` 일치 여부 검증 |
| 브라우저 승인 검증 | 구현 | 서버 발급 세션 ID와 멱등성 키 일치 여부 및 일회성 세션 검증 |
| API 키 수명주기 | 구현 | 복수 키, 1분~365일 만료, 최대 24시간 교체 유예, 즉시 폐기와 변경 이력 관리 |
| API 키 관리 경계 | 부분 구현 | 내부 트랜잭션 서비스만 제공. 관리자 인증이 없는 외부 관리 API는 의도적으로 미노출 |
| 멱등성 처리 | 구현 | 가맹점/세션·API·멱등성 키 범위의 Redis 상태 관리, 요청 지문 검증, 완료 응답 24시간 재사용 |
| 처리율 제한 | 구현 | 신뢰 프록시 체인으로 확정한 IP와 URI 기준 조회·통지 API 초당 10건 적용 |
| 요청 추적 | 구현 | `trace_id` 생성 및 MDC 저장, 응답 헤더 전달 |
| 민감정보 마스킹 | 구현 | 카드정보·비밀번호·Authorization·API 키 계열 필드를 요청·응답·외부 연동 로그에서 마스킹 |
| XSS 대응 | 부분 구현 | 파라미터·헤더 정제와 JSON 문자 이스케이프 적용. JSON 요청 본문 정제 범위는 별도 검증 필요 |
| 보안 헤더 | 구현 | 공통 필터에서 응답 헤더 설정 |
| OpenAPI | 구현 | local에서만 활성화, 운영 기본 비활성화 |
| CORS | 구현 | local 기본 출처와 운영 `CORS_ALLOWED_ORIGINS` 환경 변수를 분리하고 미설정 시 기본 거부 |
| 신뢰 프록시 | 구현 | 설정된 CIDR에서 전달된 `X-Forwarded-For`만 역순 검증해 사용 |
| L4 헬스체크 | 구현 | 파일 존재와 DB 연결을 함께 확인 |
| KMS | 부분 구현 | AES-GCM 암호화 경계는 구현. 실제 KMS HTTP 호출과 키 회전은 모의 구현 |
| 로컬 DB/Redis | 구현 | H2 및 Embedded Redis 구성 |
| CI·보안 검사 | 구현 | Java 21 전체 테스트, Dependency Review·제출, Gitleaks, Dependabot 구성 |
| Gradle 9 사전 호환성 | 구현 | Wrapper 8.7 고정 및 JUnit Platform 런타임 명시로 deprecation 경고 제거 |

## 5. 테스트 현황

| 대상 | 상태 |
| --- | --- |
| `InquiryService` 정상·미조회 | 테스트 2건 통과 |
| 통지 Outbox·상태 전이·재시도 | 테스트 5건 통과 |
| `MaskingUtil` 카드·인증정보·헤더 마스킹 | 테스트 4건 통과 |
| 신뢰 프록시 클라이언트 IP 해석 | 테스트 3건 통과 |
| 가맹점 Credential·Authorization·Filter | 테스트 6건 통과 |
| API 키 발급·교체·만료·폐기 | 테스트 6건 통과 |
| AES-GCM 암복호화 | 테스트 2건 통과 |
| 결제 세션·동시 승인 및 인프라 통합 흐름 | 테스트 17건 통과 |
| `IdempotencyAspect` 상태 전이·응답 재사용 | 테스트 6건 통과 |
| 예외·검증 분기 | 인증·인가·카드 형식·멱등성 불일치 검증 |
| Controller / Security Filter | 인증 필터와 Cert API 통합 검증 |
| Redis 멱등성 / Rate Limit | 잠금 분기 단위 테스트 및 Bucket4j 429 통합 테스트 통과 |
| Circuit Breaker | 실제 외부 통지 실패 누적 후 Closed → Open 상태 전이 통합 테스트 통과 |
| 장애 복구 | DB 장애 헬스체크, 통지 lease 만료·최대 재시도 제외 검증 |
| 애플리케이션 기동 통합 테스트 | local 프로파일 Spring Context 기동 검증 |

2026-12-24 Java 21 / Gradle Wrapper 8.7 기준 단위·통합 테스트 50건이 deprecation 경고 없이 통과했습니다. 상세 후속 과제는 [TODO](TODO.md)에 갱신합니다.
