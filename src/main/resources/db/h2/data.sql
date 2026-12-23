INSERT INTO merchant_info (merchant_id, merchant_name, status, reg_dt)
VALUES ('TEST_M001', '테스트 가맹점', 'ACTIVE', CURRENT_TIMESTAMP);

-- local 데모 키(sec_test_abc123)의 SHA-256 해시만 저장한다.
INSERT INTO merchant_api_key (
    key_id, merchant_id, secret_key_hash, status, issued_at, expires_at
) VALUES (
    'LOCAL_DEMO_KEY', 'TEST_M001',
    '7af00cb4421bb49363b8b587329b6fce47c5d18aac05929724abf26057f1c91e',
    'ACTIVE', CURRENT_TIMESTAMP, TIMESTAMP '2099-12-31 23:59:59'
);

INSERT INTO merchant_api_key_event (key_id, merchant_id, event_type, event_detail)
VALUES ('LOCAL_DEMO_KEY', 'TEST_M001', 'ISSUED', 'local profile demo key');

-- 테스트용 더미 데이터 자동 삽입
INSERT INTO payment_history (merchant_id, order_id, amount, approval_code, card_no, status, req_dt)
VALUES ('TEST_M001', 'ORD202603230001', 50000, '12345678', '1234-56**-****-1234', 'SUCCESS', CURRENT_TIMESTAMP);
