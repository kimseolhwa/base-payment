package com.github.shkim.base.common.interceptor;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.shkim.base.common.util.MaskingUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.StopWatch;
import org.springframework.util.StreamUtils;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 외부 HTTP 요청·응답의 처리 시간과 마스킹한 페이로드 기록.
 * Buffering 요청 팩토리를 통한 응답 본문의 반복 읽기 지원.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RestClientLoggingInterceptor implements ClientHttpRequestInterceptor {

    private final ObjectMapper objectMapper;

    /** 외부 호출 전후의 마스킹 로그와 처리 시간 기록. */
    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {

        // 외부 통신 로그의 인증정보와 결제정보 원문 노출 방지를 위한 선행 마스킹
        String requestBody = new String(body, StandardCharsets.UTF_8);
        String maskedReqBody = getMaskedPayload(requestBody);

        log.info("[외부 API 요청] URI: {} | Method: {} | Headers: {} | Body: {}",
                request.getURI(), request.getMethod(),
                MaskingUtil.maskHeaders(request.getHeaders()), maskedReqBody);

        StopWatch stopWatch = new StopWatch();
        stopWatch.start();

        ClientHttpResponse response;
        try {
            response = execution.execute(request, body);
        } finally {
            stopWatch.stop(); // 타임아웃과 연결 실패도 실제 대기 시간을 남긴다.
        }

        // 호출자의 응답 재사용을 위한 BufferingClientHttpRequestFactory 기반 본문 보관
        String responseBody = StreamUtils.copyToString(response.getBody(), StandardCharsets.UTF_8);
        String maskedResBody = getMaskedPayload(responseBody);

        log.info("[외부 API 응답] URI: {} | Status: {} | Time: {}ms | Body: {}",
                request.getURI(), response.getStatusCode(), stopWatch.getTotalTimeMillis(), maskedResBody);

        return response;
    }

    /** JSON 또는 Form 형식 외부 통신 페이로드의 로그용 마스킹. */
    private String getMaskedPayload(String payload) {
        if (!StringUtils.hasText(payload)) return "";
        try {
            // JSON 구조 보존 및 필드명 기준 재귀 마스킹
            if (payload.stripLeading().startsWith("{")) {
                return objectMapper.writeValueAsString(MaskingUtil.logMasking(
                        objectMapper.readValue(payload, new TypeReference<>() {})));
            }
            return MaskingUtil.logMasking(payload, "&");
        } catch (Exception e) {
            return "Unparseable Payload";
        }
    }
}
