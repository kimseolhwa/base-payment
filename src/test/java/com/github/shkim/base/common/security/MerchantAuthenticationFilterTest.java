package com.github.shkim.base.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class MerchantAuthenticationFilterTest {

    @Mock
    private MerchantCredentialService merchantCredentialService;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Authorization 헤더가 없으면 401을 반환한다")
    void rejectsMissingHeader() throws Exception {
        MerchantAuthenticationFilter filter = filter();
        MockHttpServletRequest request = request();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> { });

        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    @DisplayName("유효하지 않은 API 키는 403을 반환하고 원문을 노출하지 않는다")
    void rejectsInvalidApiKey() throws Exception {
        given(merchantCredentialService.authenticate("invalid-key")).willReturn(Optional.empty());
        MerchantAuthenticationFilter filter = filter();
        MockHttpServletRequest request = request();
        request.addHeader("Authorization", "Bearer invalid-key");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> { });

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).doesNotContain("invalid-key");
    }

    @Test
    @DisplayName("유효한 API 키는 가맹점 인증 주체를 설정한다")
    void authenticatesMerchant() throws Exception {
        given(merchantCredentialService.authenticate("valid-key")).willReturn(Optional.of("TEST_M001"));
        MerchantAuthenticationFilter filter = filter();
        MockHttpServletRequest request = request();
        request.addHeader("Authorization", "Bearer valid-key");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> assertThat(SecurityContextHolder.getContext().getAuthentication().getName())
                .isEqualTo("TEST_M001");

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    private MerchantAuthenticationFilter filter() {
        return new MerchantAuthenticationFilter(new ObjectMapper(), merchantCredentialService);
    }

    private MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/cert/session");
        request.setRequestURI("/api/v1/cert/session");
        return request;
    }
}
