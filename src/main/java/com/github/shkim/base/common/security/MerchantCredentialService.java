package com.github.shkim.base.common.security;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 가맹점 API 키를 해시하여 저장된 인증 정보와 대조.
 */
@Service
@RequiredArgsConstructor
public class MerchantCredentialService {

    private final MerchantMapper merchantMapper;
    private final ApiKeyHasher apiKeyHasher;
    private final Clock apiKeyClock;

    @Transactional
    public Optional<String> authenticate(String apiKey) {
        if (!StringUtils.hasText(apiKey)) {
            return Optional.empty();
        }

        LocalDateTime now = LocalDateTime.now(apiKeyClock);
        MerchantApiKey credential = merchantMapper.selectValidApiKeyByHash(apiKeyHasher.hash(apiKey), now);
        if (credential == null) {
            return Optional.empty();
        }

        // 인증 성공 시각만 갱신하며 키 원문은 어떤 저장 계층에도 전달하지 않는다.
        merchantMapper.updateLastUsedAt(credential.getKeyId(), now);
        return Optional.of(credential.getMerchantId());
    }
}
