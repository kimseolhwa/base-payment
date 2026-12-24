package com.github.shkim.base.noti.service;

import com.github.shkim.base.noti.dto.NotiRequests;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/** 외부 통지 HTTP 호출과 Circuit Breaker 기반 장애 격리 담당. */
@Slf4j
@Component
public class ExternalNotiClient {

    private final RestClient restClient;
    private final String endpoint;

    public ExternalNotiClient(RestClient restClient,
                              @Value("${app.notification.endpoint}") String endpoint) {
        if (!StringUtils.hasText(endpoint)) {
            throw new IllegalArgumentException("외부 통지 endpoint 설정이 필요합니다.");
        }
        this.restClient = restClient;
        this.endpoint = endpoint;
    }

    /** 설정된 통지 서버로 결제 결과 전송. 요청 데이터에 의한 목적지 변경 차단. */
    @CircuitBreaker(name = "externalApi", fallbackMethod = "fallbackExternalApi")
    public String callExternalApi(NotiRequests.SendReq request) {
        log.info("[Noti Client] 외부 통지 전송 시도");

        return restClient.post()
                .uri(endpoint)
                .body(request)
                .retrieve()
                .body(String.class);
    }

    /** 호출 실패나 Circuit Breaker 차단을 전달 계층의 재시도 대상 예외로 변환. */
    private String fallbackExternalApi(NotiRequests.SendReq request, Throwable t) {
        log.warn("[Noti Client] 외부 통지 호출 실패 또는 Circuit Breaker 차단");
        throw new NotificationDeliveryException("외부 통지 호출에 실패했습니다.", t);
    }
}
