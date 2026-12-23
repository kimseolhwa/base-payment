package com.github.shkim.base.common.security;

import java.time.LocalDateTime;

/**
 * 발급 직후 한 번만 호출자에게 전달하는 API 키 원문과 메타데이터다.
 */
public record IssuedApiKey(
        String keyId,
        String apiKey,
        LocalDateTime expiresAt
) {
}
