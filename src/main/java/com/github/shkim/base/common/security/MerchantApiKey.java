package com.github.shkim.base.common.security;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 원문을 제외한 가맹점 API 키 메타데이터와 해시를 표현한다.
 */
@Getter
@Setter
@NoArgsConstructor
public class MerchantApiKey {

    private String keyId;
    private String merchantId;
    private String secretKeyHash;
    private ApiKeyStatus status;
    private LocalDateTime issuedAt;
    private LocalDateTime expiresAt;
    private LocalDateTime graceExpiresAt;
    private LocalDateTime revokedAt;
    private String replacedByKeyId;
    private LocalDateTime lastUsedAt;

    public static MerchantApiKey active(String keyId,
                                        String merchantId,
                                        String secretKeyHash,
                                        LocalDateTime issuedAt,
                                        LocalDateTime expiresAt) {
        MerchantApiKey apiKey = new MerchantApiKey();
        apiKey.keyId = keyId;
        apiKey.merchantId = merchantId;
        apiKey.secretKeyHash = secretKeyHash;
        apiKey.status = ApiKeyStatus.ACTIVE;
        apiKey.issuedAt = issuedAt;
        apiKey.expiresAt = expiresAt;
        return apiKey;
    }
}
