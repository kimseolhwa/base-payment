package com.github.shkim.base.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class MerchantCredentialServiceTest {

    @Mock
    private MerchantMapper merchantMapper;

    @InjectMocks
    private MerchantCredentialService merchantCredentialService;

    @Test
    @DisplayName("API 키 원문 대신 SHA-256 해시로 활성 가맹점을 조회한다")
    void authenticatesHashedApiKey() {
        String hash = "7af00cb4421bb49363b8b587329b6fce47c5d18aac05929724abf26057f1c91e";
        given(merchantMapper.selectActiveMerchantIdBySecretKeyHash(hash)).willReturn("TEST_M001");

        assertThat(merchantCredentialService.authenticate("sec_test_abc123"))
                .contains("TEST_M001");
    }
}
