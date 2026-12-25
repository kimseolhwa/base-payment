# TODO

현재 구현 범위 밖에 남아 있는 개선 사항입니다.

## 데이터와 외부 연동

- MySQL용 스키마 마이그레이션 도구를 도입하고 Outbox `lease_token`을 포함한 변경 이력 관리
- 실제 KMS 연동 시 데이터 키 발급·회전·기동 실패 정책 정의
- 실제 PG 연동이 필요할 경우 승인 전문과 오류 코드, 타임아웃 및 망취소 정책 별도 설계
- 통지 수신 측이 중복 전달을 식별할 수 있는 계약과 식별자 정의

## 운영성

- 최대 재시도 횟수를 초과한 통지의 확인·재처리 정책 정의
- Actuator endpoint의 노출 범위와 운영 인증 정책 설정
- 결제 원장과 통지 이력의 보관·파기 기준 결정

## 실행 환경과 의존성

- 구버전 Redis 바이너리를 포함한 Embedded Redis를 외부 Redis 실행 방식으로 교체
- Spring Boot 4.x, Spring Framework 7, Spring Security 7과 Jackson 3 호환성 검증
- 최신 NVD 데이터로 OWASP Dependency Check를 재검증하고, 이전 보고서에서 탐지된 Spring, Jackson, MySQL Connector/J 및 Swagger UI 취약점의 적용 조건 확인과 호환 가능한 수정 버전 반영
- 저장소 배포 조건에 맞는 라이선스 선택
