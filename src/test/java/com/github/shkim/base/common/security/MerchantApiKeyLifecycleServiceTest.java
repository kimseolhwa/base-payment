package com.github.shkim.base.common.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MerchantApiKeyLifecycleServiceTest {

    @Mock
    private MerchantMapper merchantMapper;

    @Mock
    private ApiKeyGenerator apiKeyGenerator;

    @Mock
    private ApiKeyHasher apiKeyHasher;

    private Clock clock;
    private MerchantApiKeyLifecycleService lifecycleService;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(Instant.parse("2026-12-23T10:00:00Z"), ZoneId.of("Asia/Seoul"));
        lifecycleService = new MerchantApiKeyLifecycleService(
                merchantMapper, apiKeyGenerator, apiKeyHasher, clock);
    }

    @Test
    @DisplayName("발급 시 원문 대신 해시와 만료 시각을 저장한다")
    void issuesHashedApiKey() {
        given(merchantMapper.existsActiveMerchant("TEST_M001")).willReturn(1);
        given(apiKeyGenerator.generate()).willReturn("bp_new-secret");
        given(apiKeyHasher.hash("bp_new-secret")).willReturn("hashed-secret");
        given(merchantMapper.insertApiKey(any())).willReturn(1);
        given(merchantMapper.insertApiKeyEvent(anyString(), anyString(), anyString(), anyString(), any()))
                .willReturn(1);

        IssuedApiKey issued = lifecycleService.issue("TEST_M001", Duration.ofDays(30));

        ArgumentCaptor<MerchantApiKey> stored = ArgumentCaptor.forClass(MerchantApiKey.class);
        verify(merchantMapper).insertApiKey(stored.capture());
        assertThat(issued.apiKey()).isEqualTo("bp_new-secret");
        assertThat(stored.getValue().getSecretKeyHash()).isEqualTo("hashed-secret");
        assertThat(stored.getValue().getSecretKeyHash()).doesNotContain(issued.apiKey());
        assertThat(issued.expiresAt()).isEqualTo(LocalDateTime.now(clock).plusDays(30));
    }

    @Test
    @DisplayName("교체 시 새 키를 발급하고 기존 키를 제한 시간 동안 GRACE로 전환한다")
    void rotatesApiKeyWithGracePeriod() {
        MerchantApiKey current = MerchantApiKey.active(
                "KEY_OLD", "TEST_M001", "old-hash",
                LocalDateTime.now(clock).minusDays(1), LocalDateTime.now(clock).plusDays(10));
        given(merchantMapper.selectApiKeyForUpdate("KEY_OLD", "TEST_M001")).willReturn(current);
        given(apiKeyGenerator.generate()).willReturn("bp_replacement");
        given(apiKeyHasher.hash("bp_replacement")).willReturn("replacement-hash");
        given(merchantMapper.insertApiKey(any())).willReturn(1);
        given(merchantMapper.transitionToGrace(
                anyString(), anyString(), any(LocalDateTime.class), anyString())).willReturn(1);
        given(merchantMapper.insertApiKeyEvent(anyString(), anyString(), anyString(), anyString(), any()))
                .willReturn(1);

        IssuedApiKey replacement = lifecycleService.rotate(
                "TEST_M001", "KEY_OLD", Duration.ofDays(30), Duration.ofHours(2));

        verify(merchantMapper).transitionToGrace(
                "KEY_OLD", "TEST_M001", LocalDateTime.now(clock).plusHours(2), replacement.keyId());
        verify(merchantMapper).insertApiKeyEvent(
                "KEY_OLD", "TEST_M001", "ROTATED", "replacedBy=" + replacement.keyId(), LocalDateTime.now(clock));
    }

    @Test
    @DisplayName("폐기 시 상태와 정해진 사유 코드를 감사 이력에 저장한다")
    void revokesApiKeyWithAuditReason() {
        given(merchantMapper.revokeApiKey("KEY_001", "TEST_M001", LocalDateTime.now(clock))).willReturn(1);
        given(merchantMapper.insertApiKeyEvent(anyString(), anyString(), anyString(), anyString(), any()))
                .willReturn(1);

        lifecycleService.revoke("TEST_M001", "KEY_001", ApiKeyRevocationReason.COMPROMISED);

        verify(merchantMapper).insertApiKeyEvent(
                "KEY_001", "TEST_M001", "REVOKED", "COMPROMISED", LocalDateTime.now(clock));
    }

    @Test
    @DisplayName("유효기간과 교체 유예기간의 허용 범위를 검증한다")
    void validatesLifecycleDurations() {
        assertThatThrownBy(() -> lifecycleService.issue("TEST_M001", Duration.ofSeconds(30)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> lifecycleService.rotate(
                "TEST_M001", "KEY_001", Duration.ofDays(1), Duration.ofHours(25)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
