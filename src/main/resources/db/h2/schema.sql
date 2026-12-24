-- 결제 원장. 동일 가맹점 주문의 중복 승인을 최종 차단하는 복합 기본 키
CREATE TABLE IF NOT EXISTS payment_history (
    merchant_id VARCHAR(50) NOT NULL,
    order_id VARCHAR(50) NOT NULL,
    amount DECIMAL(15, 2) NOT NULL,
    approval_code VARCHAR(20),
    -- 암호화 결과의 메타데이터·IV·인증 태그 확장을 고려한 저장 길이
    card_no VARCHAR(512),
    status VARCHAR(10),
    req_dt TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (merchant_id, order_id)
 );

-- 결제 결과 통지를 비동기로 전달하기 위한 Outbox
CREATE TABLE IF NOT EXISTS noti_history (
    seq BIGINT AUTO_INCREMENT PRIMARY KEY,
   merchant_id VARCHAR(50) NOT NULL,
    order_id VARCHAR(50) NOT NULL,
    amount DECIMAL(15, 2) NOT NULL,
    payment_status VARCHAR(20) NOT NULL,
    delivery_status VARCHAR(10) NOT NULL DEFAULT 'PENDING',
    failure_count INT NOT NULL DEFAULT 0,
    last_error VARCHAR(1000),
    next_attempt_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    -- 선점 작업자만 전달 결과를 갱신할 수 있도록 발급하는 소유권 토큰
    lease_token VARCHAR(36),
    sent_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_noti_retry
    ON noti_history (delivery_status, next_attempt_at, failure_count);

-- 가맹점(Merchant) 정보 테이블 (API 인증용)
CREATE TABLE IF NOT EXISTS merchant_info (
    merchant_id VARCHAR(50) PRIMARY KEY,
    merchant_name VARCHAR(100) NOT NULL,
    status VARCHAR(10) DEFAULT 'ACTIVE',
    reg_dt TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 가맹점별 복수 API 키와 교체 유예기간 관리. 감사 목적의 폐기 키 유지
CREATE TABLE IF NOT EXISTS merchant_api_key (
    key_id VARCHAR(50) PRIMARY KEY,
    merchant_id VARCHAR(50) NOT NULL,
    secret_key_hash CHAR(64) NOT NULL UNIQUE,
    status VARCHAR(10) NOT NULL,
    issued_at TIMESTAMP NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    grace_expires_at TIMESTAMP,
    revoked_at TIMESTAMP,
    replaced_by_key_id VARCHAR(50),
    last_used_at TIMESTAMP,
    CONSTRAINT fk_api_key_merchant FOREIGN KEY (merchant_id) REFERENCES merchant_info (merchant_id)
);

CREATE INDEX IF NOT EXISTS idx_merchant_api_key_auth
    ON merchant_api_key (secret_key_hash, status, expires_at);

-- 발급·교체·폐기 이벤트의 별도 적재를 통한 키 변경 이력 추적
CREATE TABLE IF NOT EXISTS merchant_api_key_event (
    event_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    key_id VARCHAR(50) NOT NULL,
    merchant_id VARCHAR(50) NOT NULL,
    event_type VARCHAR(20) NOT NULL,
    event_detail VARCHAR(500),
    event_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_api_key_event_key FOREIGN KEY (key_id) REFERENCES merchant_api_key (key_id)
);
