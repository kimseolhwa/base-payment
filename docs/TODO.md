# TODO

현재 코드 기준의 후속 작업입니다. 이력서 공개 전에 필요한 항목부터 우선순위를 부여했습니다.

## P0 — 공개·핵심 흐름 차단 요소

- [x] `CachedBodyHttpServletRequest` 적용 후 form-urlencoded 파라미터가 유실되는 문제 수정
- [x] `CryptoUtils`가 사용하는 `payment` 도메인 키 설정
- [ ] 모의 암복호화 접두어 대신 검증 가능한 암호화 인터페이스와 local 구현 분리
- [x] 승인 폼 요청 로그에서 `cardNo`, `expiry`, `pwd2Digit` 마스킹
- [x] MyBatis DEBUG 파라미터 로그에서 카드번호가 출력되지 않도록 mapper 로그 레벨 제한
- [x] 암호화된 카드번호를 수용하도록 local DB 컬럼 길이 확장
- [ ] 결제 승인 성공·실패 통합 테스트 추가
- [x] `InquiryServiceTest`의 키 초기화와 기대값을 local 암복호화 정책에 맞게 수정
- [x] Spring Boot/OWASP/Jib 플러그인과 호환되는 Gradle Wrapper 8.7로 고정
- [x] 단위 테스트 전체 통과 상태 복구
- [x] IDE 개인 설정(`.idea/`)을 Git 추적 대상에서 제거
- [ ] 운영 DB 설정의 fallback 계정·비밀번호를 제거하고 필수 환경 변수로 전환

## P1 — 기능 정확성·보안

- [ ] API 키 하드코딩 제거: `merchant_info` 조회, 키 해시 저장, 만료·교체 정책 적용
- [ ] 승인 API 인증 예외 정책 재검토 및 세션에 바인딩된 가맹점·주문 정보 검증
- [ ] 멱등성 결과를 Redis에 저장해 동일 키 재호출 시 같은 응답 반환
- [ ] 멱등성 키를 가맹점·API 범위와 조합하고 원자적 상태 전이 적용
- [ ] `NotiService`의 DB 트랜잭션과 외부 HTTP 호출 분리
- [ ] Transactional Outbox 또는 메시지 큐로 통지 전달·재시도 보장
- [ ] `CompletableFuture.runAsync` 대신 관리되는 전용 Executor 사용
- [ ] 카드번호·유효기간 형식 검증 및 민감정보 저장 최소화
- [ ] 로그의 Authorization 토큰, 카드번호, 비밀번호 필드 마스킹 범위 확대
- [ ] 공통 예외 로그의 MDC 키를 `trace_id`로 통일해 Trace ID가 `null`로 출력되는 문제 수정
- [ ] `X-Forwarded-For` 신뢰 프록시 정책을 정의해 Rate Limit 우회 방지
- [ ] CORS 허용 출처를 프로파일별 환경 변수로 분리

## P2 — 테스트·운영성

- [ ] `InquiryService` 미조회·복호화 분기 테스트 추가
- [ ] Controller validation 및 공통 예외 응답 테스트 추가
- [ ] 인증 필터의 401/403/예외 경로 테스트 추가
- [ ] Redis 멱등성 동시성 테스트와 Bucket4j 통합 테스트 추가
- [ ] Circuit Breaker 상태 전이 및 fallback 테스트 추가
- [ ] `/health` 정상·파일 없음·DB 장애 시나리오 테스트 추가
- [ ] 실제 KMS 클라이언트 구현과 기동 실패 정책 정의
- [ ] Actuator 노출 범위와 인증 정책 설정
- [ ] 구조화 로그, 메트릭, 알림(Webhook 등) 연동
- [ ] GitHub Actions에 `./gradlew test`와 의존성 취약점 검사를 추가

## P3 — 저장소·문서

- [ ] 라이선스 선택 및 `LICENSE` 추가
- [ ] GitHub About 설명·Topics·홈페이지 URL 설정
- [ ] 브랜치 보호와 Pull Request 템플릿 설정
- [ ] API 응답 예시와 결제창 스크린샷 추가
- [ ] 운영 구성 예시를 실제 비밀값 없이 별도 문서화
- [ ] 커밋 전 secret scanning 도구(gitleaks 등) 자동화

## 완료 기준

- `./gradlew clean test` 통과
- local 프로파일 기동 후 조회·세션·승인 주요 흐름 확인
- 공개 파일과 Git 전체 이력에서 실제 자격 증명·인증서가 발견되지 않음
- README의 구현 상태가 코드와 일치함

## 2026-12-23 검증 기록

- Java 21 / Gradle Wrapper 8.7: 컴파일 성공, 단위 테스트 4건 통과
- local 기동 성공: H2, Embedded Redis, Swagger 초기화 확인
- API 확인: 조회 200, 세션 발급 200, 결제창 200
- 승인 확인: form-urlencoded 요청 200, 원장 저장 및 fallback 통지 실행
- 로그 확인: 카드번호 `4111********1111`, 유효기간 `****`, 비밀번호 `**`로 마스킹
- `/health`: `l4check.txt`가 없어 503 `MAINTENANCE` 반환
