package com.github.shkim.base.common.security;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * 예측할 수 없는 가맹점 API 키 원문을 생성한다.
 */
@Component
public class ApiKeyGenerator {

    private static final int KEY_BYTES = 32;
    private final SecureRandom secureRandom = new SecureRandom();

    public String generate() {
        byte[] randomBytes = new byte[KEY_BYTES];
        secureRandom.nextBytes(randomBytes);
        return "bp_" + Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }
}
