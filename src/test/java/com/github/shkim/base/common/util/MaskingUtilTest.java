package com.github.shkim.base.common.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MaskingUtilTest {

    @Test
    @DisplayName("결제 승인 폼의 카드번호, 유효기간, 비밀번호를 마스킹한다")
    void masksPaymentFormParameters() {
        String payload = "sessionId=session-1&cardNo=4111111111111111&expiry=1228&pwd2Digit=12";

        String masked = MaskingUtil.logMasking(payload, "&");

        assertThat(masked)
                .contains("cardNo=4111********1111")
                .contains("expiry=****")
                .contains("pwd2Digit=**")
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
}
