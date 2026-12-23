package com.github.shkim.base.common.web;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class ClientIpResolverTest {

    @Test
    @DisplayName("신뢰하지 않는 요청의 X-Forwarded-For는 무시한다")
    void ignoresForwardedHeaderFromUntrustedRemote() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8");
        HttpServletRequest request = request("203.0.113.10", "198.51.100.20");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.10");
    }

    @Test
    @DisplayName("신뢰 프록시 체인을 오른쪽부터 제거해 원본 클라이언트를 구한다")
    void resolvesFirstUntrustedAddressFromProxyChain() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8,192.168.0.0/16");
        HttpServletRequest request = request("10.0.0.5", "198.51.100.20, 192.168.1.7");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.20");
    }

    @Test
    @DisplayName("유효하지 않은 신뢰 프록시 CIDR은 기동 단계에서 거부한다")
    void rejectsInvalidTrustedProxyCidr() {
        assertThatThrownBy(() -> new ClientIpResolver("10.0.0.0/99"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private HttpServletRequest request(String remoteAddress, String forwardedFor) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        given(request.getRemoteAddr()).willReturn(remoteAddress);
        given(request.getHeader("X-Forwarded-For")).willReturn(forwardedFor);
        return request;
    }
}
