package com.github.shkim.base.noti.service;

import com.github.shkim.base.noti.dto.NotiRequests;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ExternalNotiClientTest {

    private static final String ENDPOINT = "http://localhost:18080/notifications";

    @Test
    @DisplayName("설정된 endpoint로 통지를 전송하고 성공 응답을 반환한다")
    void sendsNotificationToConfiguredEndpoint() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ExternalNotiClient client = new ExternalNotiClient(builder.build(), ENDPOINT);
        server.expect(once(), requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("OK", MediaType.TEXT_PLAIN));

        assertThat(client.callExternalApi(request())).isEqualTo("OK");
        server.verify();
    }

    @Test
    @DisplayName("외부 통지 서버 오류를 호출 실패로 전달한다")
    void propagatesNotificationFailure() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ExternalNotiClient client = new ExternalNotiClient(builder.build(), ENDPOINT);
        server.expect(once(), requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.callExternalApi(request()))
                .isInstanceOf(RestClientResponseException.class);
        server.verify();
    }

    private NotiRequests.SendReq request() {
        return new NotiRequests.SendReq(
                "TEST_M001", "ORD001", new BigDecimal("1000"), "SUCCESS");
    }
}
