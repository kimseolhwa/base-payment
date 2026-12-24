package com.github.shkim.base.common.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import org.springframework.http.HttpHeaders;

import static org.assertj.core.api.Assertions.assertThat;

class MaskingUtilTest {

    @Test
    @DisplayName("결제 승인 폼의 카드번호, 유효기간, 비밀번호를 마스킹한다")
    void masksPaymentFormParameters() {
        String payload = "sessionId=session-1&Idempotency-Key=session-1&cardNo=4111111111111111&expiry=1228&pwd2Digit=12";

        String masked = MaskingUtil.logMasking(payload, "&");

        assertThat(masked)
                .contains("cardNo=4111********1111")
                .contains("expiry=****")
                .contains("pwd2Digit=**")
                .doesNotContain("session-1")
                .doesNotContain("4111111111111111");
    }

    @Test
    @DisplayName("JSON 형태의 카드번호 필드도 마스킹한다")
    void masksPaymentJsonFields() {
        Map<String, Object> masked = MaskingUtil.logMasking(Map.of(
                "cardNo", "4111111111111111",
                "pwd2Digit", "12"
        ));

        assertThat(masked.get("cardNo")).isEqualTo("4111********1111");
        assertThat(masked.get("pwd2Digit")).isEqualTo("**");
    }

    @Test
    @DisplayName("인증 토큰과 비밀키 계열 필드를 전체 마스킹한다")
    void masksCredentials() {
        Map<String, Object> masked = MaskingUtil.logMasking(Map.of(
                "authorization", "Bearer secret-token",
                "apiKey", "api-secret",
                "password", "password-value"
        ));

        assertThat(masked.get("authorization")).isEqualTo("*******************");
        assertThat(masked.get("apiKey")).isEqualTo("**********");
        assertThat(masked.get("password")).isEqualTo("**************");
    }

    @Test
    @DisplayName("외부 요청 헤더의 Authorization 값만 마스킹한다")
    void masksAuthorizationHeader() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("secret-token");
        headers.set("X-Request-Id", "request-1");

        Map<String, java.util.List<String>> masked = MaskingUtil.maskHeaders(headers);

        assertThat(masked.get(HttpHeaders.AUTHORIZATION).getFirst())
                .doesNotContain("secret-token")
                .matches("\\*+");
        assertThat(masked.get("X-Request-Id")).containsExactly("request-1");
    }
}
