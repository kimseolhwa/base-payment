# 공개 저장소 보안 점검

## 점검 범위

- 현재 추적 파일과 작업 트리의 설정·소스·문서
- DB, Redis, KMS, 인증서 및 환경 변수 관련 설정
- 일반적인 비밀정보 패턴과 개인 IDE 설정

## 확인된 공개용 샘플 값

- `sec_test_abc123`: 로컬 데모용 고정 Bearer 키
- H2 사용자 `sa`와 빈 비밀번호
- `db-real.yml`의 `localuser` / `localpass` fallback
- KMS URL과 KeySet ID: 실제 연동이 아닌 예시 값

위 값은 실제 운영 자격 증명으로 사용해서는 안 됩니다. README와 코드에서 샘플임을 명시하고, 운영 프로파일은 환경 변수가 없으면 시작하지 않도록 변경하는 것이 안전합니다.

## 공개 전 조치 권장

1. Git 전체 이력에 실제 비밀값, 인증서 또는 개인 정보가 없었는지 별도 secret scanner로 확인합니다.
2. `db-real.yml`의 DB fallback 값을 제거하고 `DB_URL`, `DB_USER`, `DB_PASS`를 필수화합니다.
3. 코드의 고정 API 키를 local 전용 설정으로 이동하고 운영 프로파일에서는 비활성화합니다.
4. 운영용 `.env`, `*.pem`, `*.p12`, `*.jks`, keystore 파일이 Git에 추가되지 않도록 pre-commit/CI 검사를 둡니다.

## 현재 `.gitignore` 보호 범위

- 환경 파일: `.env`, `.env.*` (예제 파일 제외)
- 인증서·키 저장소: PEM, PKCS#12, JKS, keystore
- 로그, 빌드 결과, IDE 개인 설정

이 문서는 정적 검토 결과이며, 이미 공개된 비밀정보가 발견되면 파일 삭제만으로 충분하지 않습니다. 해당 자격 증명을 즉시 폐기·교체하고 Git 이력 정리를 별도로 수행해야 합니다.

## 2026-12-23 점검 결과

- 현재 추적 파일명에서 환경 파일, 개인 키, 인증서, keystore 파일은 발견되지 않음
- 현재 파일과 Git patch 이력의 고신뢰 패턴(AWS 키, 개인 키 헤더, GitHub/OpenAI/Slack 토큰)에서 일치 항목 없음
- `db-real.yml`의 `localpass`와 `sec_test_abc123`은 코드상 공개 데모 값으로 확인됨
- `.idea/`는 Git 인덱스에서 제거했으며 로컬 IDE 설정은 유지됨
- 승인 폼의 카드번호·유효기간·비밀번호 마스킹과 MyBatis 파라미터 로그 차단 확인
- 전용 도구(gitleaks/trufflehog)는 설치되어 있지 않아 정규식 기반 정적 점검만 수행함
