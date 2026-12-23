-- 애플리케이션 기동 시 테이블 자동 생성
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

-- 노티 발송 이력 테이블
CREATE TABLE IF NOT EXISTS noti_history (
    seq BIGINT AUTO_INCREMENT PRIMARY KEY,
   merchant_id VARCHAR(50) NOT NULL,
    order_id VARCHAR(50) NOT NULL,
    amount DECIMAL(15, 2) NOT NULL,
    payment_status VARCHAR(20) NOT NULL,
    delivery_status VARCHAR(10) NOT NULL DEFAULT 'PENDING',
    failure_count INT NOT NULL DEFAULT 0,
    last_error VARCHAR(1000),
    next_attempt_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sent_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_noti_retry
    ON noti_history (delivery_status, next_attempt_at, failure_count);

-- 가맹점(Merchant) 정보 테이블 (API 인증용)
CREATE TABLE IF NOT EXISTS merchant_info (
    merchant_id VARCHAR(50) PRIMARY KEY,
    secret_key_hash CHAR(64) NOT NULL UNIQUE,
    merchant_name VARCHAR(100) NOT NULL,
    status VARCHAR(10) DEFAULT 'ACTIVE',
    reg_dt TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
