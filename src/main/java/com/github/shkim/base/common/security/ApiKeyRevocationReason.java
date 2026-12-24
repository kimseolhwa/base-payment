package com.github.shkim.base.common.security;

/**
 * 감사 로그의 자유 입력값과 비밀정보 유입을 제한하는 API 키 폐기 사유.
 */
public enum ApiKeyRevocationReason {
    COMPROMISED,
    MERCHANT_REQUEST,
    ADMIN_REQUEST,
    UNUSED
}
