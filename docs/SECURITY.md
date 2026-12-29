# 보안 처리와 제약

## API 인증과 접근 검증

가맹점 API는 `Authorization: Bearer` 토큰을 사용합니다. API 키 원문은 DB에 저장하지 않고 SHA-256 해시, 상태, 만료 시각과 변경 이력만 관리합니다. 인증 후 조회, 세션 발급, 통지 요청의 `merchantId`가 인증된 가맹점과 일치하는지 확인합니다.

브라우저 승인 API는 가맹점 API 키 대신 서버가 발급한 결제 세션과 같은 값의 `Idempotency-Key`를 검증합니다. 세션 ID가 승인 권한 역할을 하므로 로그와 Tomcat access log의 쿼리 문자열에서 원문을 제외합니다.

`returnUrl`은 `PAYMENT_ALLOWED_RETURN_ORIGINS`에 설정한 origin만 허용합니다. 외부 통지 목적지도 서버의 `NOTIFICATION_ENDPOINT` 설정으로만 지정합니다.

## 카드정보와 로그

- 카드번호는 AES-GCM으로 암호화해 결제 원장에 저장합니다.
- 조회 응답에는 복호화한 카드번호 원문 대신 앞 4자리와 뒤 4자리만 표시합니다.
- 유효기간과 비밀번호 앞 2자리는 승인 입력 검증에만 사용하고 DB에 저장하지 않습니다.
- 요청·응답 및 외부 통신 로그에서 카드번호, 유효기간, 비밀번호, API 키, Authorization, 결제 세션 ID와 멱등성 키를 마스킹합니다.
- Tomcat access log는 쿼리 문자열을 기록하지 않습니다.
- 멱등성 Redis 레코드에는 요청 원문 대신 HMAC 요청 지문을 저장합니다.

## local 데모 설정

local Redis는 Compose의 공식 Redis 이미지로 실행하며 `127.0.0.1:6379`에만 포트를 공개합니다. 인증과 영속 볼륨을 설정하지 않으므로 로컬 데모 데이터만 사용해야 합니다.

다음 값은 local 실행에만 사용하는 공개 샘플입니다.

- API 키: `sec_test_abc123`
- H2 사용자: `sa`, 빈 비밀번호
- local 멱등성 HMAC 키와 모의 KMS key-set

운영 프로파일에서는 DB 접속 정보, `IDEMPOTENCY_HMAC_KEY`, `KMS_SERVER_URL`, KMS key-set, CORS·returnUrl 허용 목록과 외부 통지 endpoint를 환경 설정으로 주입해야 합니다. 공개된 local 값을 실제 자격 증명으로 사용하면 안 됩니다.

## KMS와 PG 연동 범위

`CryptoService`와 AES-GCM 구현은 암복호화 경계를 분리하지만 `KmsKeyLoader`는 실제 KMS와 통신하지 않고 local 키 소재를 생성합니다. 키 회전, 접근 정책, 감사 로그와 HSM/KMS 기반 데이터 키 처리는 구현하지 않습니다.

결제 승인은 모의 승인번호를 생성하며 실제 PG 또는 카드사와 통신하지 않습니다. 실제 카드정보를 입력하거나 저장하는 용도로 사용할 수 없습니다.

## 저장소 비밀정보 검사

`.env`, 개인 키, 인증서, keystore, 로그와 IDE 설정은 `.gitignore`에서 제외합니다. GitHub Actions는 Gitleaks로 전체 Git 이력을 검사하며 Dependabot과 Dependency Review 설정을 유지합니다. 데모 값과 실제 비밀정보를 구분하더라도 운영 자격 증명이 노출된 경우에는 즉시 폐기·교체해야 합니다.

OWASP Dependency Check는 `NVD_API_KEY` 환경 변수를 통해 NVD API 키를 주입받아 별도 태스크로 실행합니다. 생성 보고서와 로컬 NVD 캐시는 빌드 산출물로 관리하며 저장소에 포함하지 않습니다. 보고서의 탐지 방식과 패키지 경로를 공급자 권고와 함께 확인하며, 도구의 종료 코드가 남아 있지 않으면 보고서 내용만으로 Gradle 태스크 성공 여부를 단정하지 않습니다.

최신 취약점 상태는 새 NVD 데이터로 검사한 결과가 있을 때만 판단합니다. 환경 변수나 NVD 접근이 준비되지 않은 경우 이전 보고서를 최신 결과로 간주하지 않으며, 보고서가 없다는 사실도 취약점이 없다는 의미가 아닙니다. `failBuildOnCVSS` 기준은 7.0으로 유지합니다.

2026-12-29 22:58 KST 보고서는 161개 의존성을 확인했으며 NVD 마지막 확인 시각은 22:58:31 KST입니다. Springdoc 3.3.1이 Swagger UI 5.36.0 WebJar를 포함하고, 번들 JavaScript에서 DOMPurify 3.4.17이 확인됐습니다. Dependency Check의 RetireJS 탐지로 CPE 매칭 오탐은 아닙니다.

- CVE-2026-140391: DOMPurify 3.4.18 미만 영향, 3.4.18에서 수정. 보고서는 Medium, DOMPurify 권고는 Moderate로 분류합니다.
- CVE-2026-144292: DOMPurify 3.5.0 미만 영향, 3.5.0에서 수정. 보고서는 High이며 [NVD CVE 기록](https://nvd.nist.gov/vuln/detail/CVE-2026-144292)의 CVSS 4.0 점수는 7.6입니다. DOMPurify 권고 페이지의 심각도 표기는 Low로 달라 점수와 함께 확인했습니다.

두 CVE가 `swagger-ui-bundle.js`와 `swagger-ui-es-bundle.js`에 각각 탐지돼 고유 CVE 2개가 총 4건으로 표시됐습니다. 억제 항목은 없습니다. 두 권고의 공격 전제는 DOMPurify에 `SAFE_FOR_TEMPLATES: true`를 지정하고 정화 결과를 Vue 또는 AngularJS 같은 템플릿 엔진이 다시 파싱하는 경우입니다. 현재 WebJar 코드에서는 해당 옵션을 활성화하는 호출을 확인하지 않았고 프로젝트도 정화 결과를 템플릿 엔진에서 재파싱하지 않습니다. 따라서 번들에 취약 버전이 포함된 점은 사실이나, 문서·결제 흐름에서 권고의 공격 전제는 확인되지 않았습니다.

검사 시점의 Springdoc 3.3.1은 Spring Boot 4.2 계열 지원 릴리스이며 Swagger UI 5.36.0을 포함합니다. 확인한 Swagger UI 최신 안정 릴리스도 5.36.0이어서 DOMPurify 수정 버전을 포함한 호환 패치가 없습니다. Swagger UI 의존성만 임의로 덮어쓰거나 번들 파일을 수정하지 않았습니다. Swagger UI와 API 문서는 local 프로파일에서만 활성화되며, 이 프로파일은 기본 실행 프로파일입니다. 인증이 적용되지 않은 문서 UI를 신뢰할 수 없는 네트워크에 노출하지 않아야 합니다. 이 의존성이 수정된 호환 릴리스로 갱신되면 다시 검사해야 합니다. [CVE-2026-140391 권고](https://github.com/cure53/DOMPurify/security/advisories/GHSA-qm7q-q8h9-jg8q), [CVE-2026-144292 권고](https://github.com/cure53/DOMPurify/security/advisories/GHSA-hrxw-jjj6-2g2j), [Springdoc 3.3.1 릴리스](https://github.com/springdoc/springdoc-openapi/releases/tag/v3.3.1), [Swagger UI 릴리스](https://github.com/swagger-api/swagger-ui/releases)
