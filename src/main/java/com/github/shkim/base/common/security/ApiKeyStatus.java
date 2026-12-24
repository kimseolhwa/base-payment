package com.github.shkim.base.common.security;

/**
 * 가맹점 API 키의 수명주기 상태.
 */
public enum ApiKeyStatus {
    ACTIVE,
    GRACE,
    REVOKED
}
