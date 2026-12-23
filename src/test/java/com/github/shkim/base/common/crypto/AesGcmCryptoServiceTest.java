package com.github.shkim.base.common.crypto;

import com.github.shkim.base.common.config.KmsKeyLoader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AesGcmCryptoServiceTest {

    private final AesGcmCryptoService cryptoService = new AesGcmCryptoService();

    @BeforeEach
    void setUp() {
        KmsKeyLoader.KEY_CACHE.put("payment", "test-payment-key-material");
    }

    @AfterEach
    void tearDown() {
        KmsKeyLoader.KEY_CACHE.remove("payment");
    }

    @Test
    @DisplayName("AES-GCM으로 암호화한 값은 다시 원문으로 복호화된다")
    void encryptAndDecrypt() {
        String encrypted = cryptoService.encrypt("payment", "4111111111111111");

        assertThat(encrypted)
                .startsWith("v1:")
                .doesNotContain("4111111111111111");
        assertThat(cryptoService.decrypt("payment", encrypted)).isEqualTo("4111111111111111");
    }

    @Test
    @DisplayName("같은 평문도 매번 다른 IV로 암호화된다")
    void usesRandomIv() {
        String first = cryptoService.encrypt("payment", "4111111111111111");
        String second = cryptoService.encrypt("payment", "4111111111111111");

        assertThat(first).isNotEqualTo(second);
    }
}
