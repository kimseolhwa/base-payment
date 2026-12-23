package com.github.shkim.base.common.security;

import com.github.shkim.base.common.exception.MerchantAuthorizationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MerchantAuthorizationServiceTest {

    private final MerchantAuthorizationService authorizationService = new MerchantAuthorizationService();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("인증 가맹점과 요청 가맹점이 같으면 접근을 허용한다")
    void allowsSameMerchant() {
        authenticate("TEST_M001");

        assertThatCode(() -> authorizationService.verifyMerchant("TEST_M001"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("다른 가맹점의 리소스 요청은 거부한다")
    void deniesDifferentMerchant() {
        authenticate("TEST_M001");

        assertThatThrownBy(() -> authorizationService.verifyMerchant("OTHER_MERCHANT"))
                .isInstanceOf(MerchantAuthorizationException.class);
    }

    private void authenticate(String merchantId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(merchantId, null, Collections.emptyList()));
    }
}
