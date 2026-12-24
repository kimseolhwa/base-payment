# TODO

현재 코드 기준의 후속 작업입니다. 이력서 공개 전에 필요한 항목부터 우선순위를 부여했습니다.

## P0 — 공개·핵심 흐름 차단 요소

- [x] `CachedBodyHttpServletRequest` 적용 후 form-urlencoded 파라미터가 유실되는 문제 수정
- [x] 카드정보 암복호화에 사용하는 `payment` 도메인 키 설정
- [x] `CryptoService` 인터페이스와 AES-256-GCM 구현으로 모의 접두어 암호화 교체
- [x] 승인 폼 요청 로그에서 `cardNo`, `expiry`, `pwd2Digit` 마스킹
- [x] MyBatis DEBUG 파라미터 로그에서 카드번호가 출력되지 않도록 mapper 로그 레벨 제한
- [x] 암호화된 카드번호를 수용하도록 local DB 컬럼 길이 확장
- [x] 결제 승인 성공·인증·인가·검증 실패 통합 테스트 추가
- [x] `InquiryServiceTest`의 키 초기화와 기대값을 local 암복호화 정책에 맞게 수정
- [x] Spring Boot/OWASP/Jib 플러그인과 호환되는 Gradle Wrapper 8.7로 고정
- [x] 단위 테스트 전체 통과 상태 복구
- [x] IDE 개인 설정(`.idea/`)을 Git 추적 대상에서 제거
- [x] 운영 DB fallback 계정·비밀번호 제거 및 환경 변수 필수화

## P1 — 기능 정확성·보안

- [x] API 키 하드코딩 제거: SHA-256 해시 기반 `merchant_info` 활성 가맹점 조회
- [x] API 키 만료·복수 키·교체 유예 및 폐기 이력 정책 적용
- [ ] 관리자 인증을 적용한 API 키 발급·교체·폐기 관리 API 구현
- [ ] 운영 DB용 `merchant_api_key` 스키마 마이그레이션 적용
- [x] 인증 가맹점과 요청 `merchantId` 소유권 검증
- [x] 승인 API에서 서버 발급 세션과 멱등성 키 일치 여부 검증
- [x] 멱등성 결과를 Redis에 24시간 저장해 동일 요청 재호출 시 같은 응답 반환
- [x] 멱등성 키를 가맹점/세션·API 범위와 조합하고 원자적 상태 전이 적용
- [x] 동일 키의 요청 지문 불일치 거부 및 실패 요청 재시도 허용
- [x] `NotiService`의 DB 트랜잭션과 외부 HTTP 호출 분리
- [x] Transactional Outbox로 승인 원장과 `PENDING` 통지를 원자적으로 저장
- [x] `CompletableFuture.runAsync` 대신 Spring 관리 전용 Executor 사용
- [x] 통지 상태와 실패 횟수·마지막 오류·다음 시도 시각 기록
- [x] lease 선점과 스케줄러로 실패 통지 최대 5회 재시도
- [ ] 최대 재시도 초과 통지의 운영자 재처리·알림 기능 추가
- [x] 카드번호·유효기간·비밀번호 앞 2자리 형식 검증
- [x] 민감정보 비저장·TTL·운영 보관기간 검토 원칙 문서화
- [ ] 운영 보관기간 확정 후 DB 데이터 자동 파기 작업 구현
- [x] 로그의 Authorization 토큰, API 키, 카드번호, 비밀번호 필드 마스킹 범위 확대
- [x] 공통 예외 로그의 MDC 키를 `trace_id`로 통일
- [x] `X-Forwarded-For` 신뢰 프록시 CIDR 정책을 적용해 Rate Limit 우회 방지
- [x] CORS 허용 출처를 local 기본값과 운영 환경 변수로 분리

## P2 — 테스트·운영성

- [x] `InquiryService` 정상·미조회·복호화 분기 테스트 추가
- [x] Cert Controller validation 및 공통 예외 응답 통합 테스트 추가
- [x] 인증 필터의 401/403/성공 경로 테스트 추가
- [x] Redis 멱등성 잠금 분기와 Bucket4j 429 통합 테스트 추가
- [x] Redis 멱등성 실제 동시성 테스트 추가
- [x] Circuit Breaker 상태 전이 및 fallback 테스트 추가
- [x] `/health` 정상·파일 없음 시나리오 테스트 추가
- [x] `/health` DB 장애 시나리오 테스트 추가
- [ ] 실제 KMS 클라이언트 구현과 기동 실패 정책 정의
- [ ] Actuator 노출 범위와 인증 정책 설정
- [ ] 구조화 로그, 메트릭, 알림(Webhook 등) 연동
- [x] GitHub Actions에 `./gradlew clean test`와 의존성 취약점 검사를 추가
- [x] Gradle 9 전환 전 테스트 프레임워크 구현 자동 주입 deprecation 경고 제거

## P3 — 저장소·문서

- [ ] 라이선스 선택 및 `LICENSE` 추가
- [ ] GitHub About 설명·Topics·홈페이지 URL 설정
- [ ] 브랜치 보호와 Pull Request 템플릿 설정
- [ ] API 응답 예시와 결제창 스크린샷 추가
- [ ] 운영 구성 예시를 실제 비밀값 없이 별도 문서화
- [x] GitHub Actions 전체 이력 gitleaks 검사와 Dependabot 자동화
- [ ] 원격 저장소 첫 Security 워크플로 실행 결과 확인

## 완료 기준

- `./gradlew clean test` 통과
- local 프로파일 기동 후 조회·세션·승인 주요 흐름 확인
- 공개 파일과 Git 전체 이력에서 실제 자격 증명·인증서가 발견되지 않음
- README의 구현 상태가 코드와 일치함

## 2026-12-23 검증 기록

- Java 21 / Gradle Wrapper 8.7: 컴파일 성공, 단위·통합 테스트 50건 통과
- API 키 원문 하드코딩 제거, SHA-256 해시 기반 활성 가맹점 조회 확인
- 인증 가맹점과 요청 가맹점 불일치 시 403 응답 확인
- AES-256-GCM 암복호화 및 랜덤 IV 검증
- 중복 주문 409, 필수 파라미터 누락 400, Rate Limit 429 응답 검증
- Circuit Breaker Open 상태 전이와 헬스체크 503/200 검증
- 완료된 결제 요청 재호출 시 원장 중복 저장 없이 동일 응답 반환 검증
- 승인 원장과 통지 Outbox 동시 저장, 통지 성공·실패 상태 전이와 재시도 검증
- 동일 멱등성 키 동시 승인 시 결제 원장과 Outbox가 각각 1건만 저장되는지 검증
- 신뢰 프록시·CORS·인증정보 마스킹 및 DB 장애 헬스체크 검증
- API 키 원문 비저장, 복수 키 인증, 만료 거부, 교체 유예와 폐기 이력 검증

## 2026-12-24 검증 기록

- `junit-platform-launcher` 런타임 의존성을 명시해 Gradle 9에서 제거되는 자동 주입 의존 해소
- `./gradlew clean test --warning-mode all`: deprecation 경고 없이 테스트 50건 통과
- local 기동 성공: H2, Embedded Redis, Swagger 초기화 확인
- API 확인: 조회 200, 세션 발급 200, 결제창 200
- 승인 확인: form-urlencoded 요청 200, 원장과 통지 Outbox 저장 및 비동기 전달 실행
- 로그 확인: 카드번호 `4111********1111`, 유효기간 `****`, 비밀번호 `**`로 마스킹
- `/health`: `l4check.txt`가 없어 503 `MAINTENANCE` 반환
