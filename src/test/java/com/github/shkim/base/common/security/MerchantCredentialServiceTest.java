package com.github.shkim.base.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MerchantCredentialServiceTest {

    @Mock
    private MerchantMapper merchantMapper;

    @Mock
    private ApiKeyHasher apiKeyHasher;

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-23T10:00:00Z"), ZoneId.of("Asia/Seoul"));

    @Test
    @DisplayName("API 키 원문 대신 SHA-256 해시로 활성 가맹점을 조회한다")
    void authenticatesHashedApiKey() {
        String hash = "7af00cb4421bb49363b8b587329b6fce47c5d18aac05929724abf26057f1c91e";
        MerchantApiKey credential = MerchantApiKey.active(
                "KEY_001",
                "TEST_M001",
                hash,
                LocalDateTime.now(clock).minusDays(1),
                LocalDateTime.now(clock).plusDays(1));
        given(apiKeyHasher.hash("sec_test_abc123")).willReturn(hash);
        given(merchantMapper.selectValidApiKeyByHash(hash, LocalDateTime.now(clock))).willReturn(credential);
        MerchantCredentialService merchantCredentialService =
                new MerchantCredentialService(merchantMapper, apiKeyHasher, clock);

        assertThat(merchantCredentialService.authenticate("sec_test_abc123"))
                .contains("TEST_M001");
        verify(merchantMapper).updateLastUsedAt("KEY_001", LocalDateTime.now(clock));
    }
}
