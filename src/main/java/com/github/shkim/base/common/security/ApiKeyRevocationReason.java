package com.github.shkim.base.common.security;

/**
 * 감사 로그에 자유 입력값이나 비밀정보가 섞이지 않도록 제한한 API 키 폐기 사유다.
 */
public enum ApiKeyRevocationReason {
    COMPROMISED,
    MERCHANT_REQUEST,
    ADMIN_REQUEST,
    UNUSED
}
