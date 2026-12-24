package com.github.shkim.base.common.security;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

/** 가맹점 API 키 해시와 활성·유효기간·교체 유예 조건을 만족하는 인증정보 대조. */
@Service
@RequiredArgsConstructor
public class MerchantCredentialService {

    private final MerchantMapper merchantMapper;
    private final ApiKeyHasher apiKeyHasher;
    private final Clock apiKeyClock;

    /** 키 원문 저장 없이 해시 기반 인증 및 마지막 사용 시각 갱신. */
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

        // 인증 성공 시각만 갱신하고 키 원문의 저장 계층 전달 방지
        merchantMapper.updateLastUsedAt(credential.getKeyId(), now);
        return Optional.of(credential.getMerchantId());
    }
}
