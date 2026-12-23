package com.github.shkim.base.common.security;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

/**
 * 가맹점 API 키를 해시하여 저장된 인증 정보와 대조.
 */
@Service
@RequiredArgsConstructor
public class MerchantCredentialService {

    private final MerchantMapper merchantMapper;

    public Optional<String> authenticate(String apiKey) {
        if (!StringUtils.hasText(apiKey)) {
            return Optional.empty();
        }

        String merchantId = merchantMapper.selectActiveMerchantIdBySecretKeyHash(sha256(apiKey));
        return Optional.ofNullable(merchantId);
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 알고리즘을 사용할 수 없습니다.", e);
        }
    }
}
