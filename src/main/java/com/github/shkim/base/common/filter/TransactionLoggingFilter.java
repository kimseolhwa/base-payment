package com.github.shkim.base.common.filter;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.shkim.base.common.util.MaskingUtil;
import com.github.shkim.base.common.web.ClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StopWatch;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 요청 추적 ID 관리 및 요청·응답의 민감정보 마스킹 기록.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class TransactionLoggingFilter extends OncePerRequestFilter {

    private static final String TRACE_ID_KEY = "trace_id";
    private final ObjectMapper objectMapper;
    private final ClientIpResolver clientIpResolver;

    public TransactionLoggingFilter(ObjectMapper objectMapper, ClientIpResolver clientIpResolver) {
        this.objectMapper = objectMapper;
        this.clientIpResolver = clientIpResolver;
    }

    /**
     * 개발 도구와 정적 리소스의 본문 캐싱·거래 로그 대상 제외.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        // H2 콘솔과 정적 리소스의 거래 추적용 본문 캐싱 제외
        return path.startsWith("/h2-console") || path.startsWith("/favicon.ico");
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        CachedBodyHttpServletRequest cachingRequest = new CachedBodyHttpServletRequest(request);
        ContentCachingResponseWrapper cachingResponse = new ContentCachingResponseWrapper(response);

        String traceId = resolveOrGenerateTraceId(cachingRequest);
        // 같은 요청의 Filter, Controller, Mapper 로그를 하나의 식별자로 연결
        MDC.put(TRACE_ID_KEY, traceId);

        response.setHeader("X-Trace-Id", traceId);

        String clientIp = clientIpResolver.resolve(request);
        StopWatch stopWatch = new StopWatch();
        stopWatch.start();

        try {
            filterChain.doFilter(cachingRequest, cachingResponse);
        } finally {
            stopWatch.stop();

            String maskedRequestPayload = getMaskedRequestPayload(cachingRequest);

            log.info("[REQUEST] IP: {} | URI: {} | Method: {} | Payload: {}",
                    clientIp, request.getRequestURI(), request.getMethod(),
                    maskedRequestPayload);

            String contentType = response.getContentType();
            String payloadLog;

            if ("/api/v1/cert/session".equals(request.getRequestURI())) {
                payloadLog = "[Payment Session Response Omitted]";
            } else if (contentType != null && contentType.contains(MediaType.TEXT_HTML_VALUE)) {
                payloadLog = "[HTML View Response]";
            } else {
                String rawResponseBody = new String(cachingResponse.getContentAsByteArray(), StandardCharsets.UTF_8);
                payloadLog = getMaskedJsonPayload(rawResponseBody);
            }

            log.info("[RESPONSE] Status: {} | Time: {}ms | Payload: {}",
                    response.getStatus(), stopWatch.getTotalTimeMillis(), payloadLog);

            cachingResponse.copyBodyToResponse();
            MDC.clear();
        }
    }

    /**
     * 전달된 추적 ID 재사용 및 미존재 시 merchantId 접두어 기반 생성.
     *
     * @param request 캐싱된 HTTP 요청
     * @return 20자리 요청 추적 ID
     */
    private String resolveOrGenerateTraceId(CachedBodyHttpServletRequest request) {
        String incomingTraceId = Optional.ofNullable(request.getHeader("X-Trace-Id"))
                .filter(StringUtils::hasText)
                .orElseGet(() -> request.getParameter("trace_id"));

        if (StringUtils.hasText(incomingTraceId)) {
            return incomingTraceId;
        }

        String merchantId = extractMerchantId(request);
        String random15 = UUID.randomUUID().toString().replace("-", "").substring(0, 15).toUpperCase();

        if (!StringUtils.hasText(merchantId)) {
            return UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase();
        } else {
            String prefix = merchantId.trim();
            if (prefix.length() < 5) {
                prefix = String.format("%-5s", prefix).replace(' ', '0');
            } else {
                prefix = prefix.substring(0, 5);
            }
            return prefix.toUpperCase() + random15;
        }
    }

    /**
     * 파라미터 또는 JSON 본문에서 trace_id 접두어용 가맹점 ID 추출.
     *
     * @param request 캐싱된 HTTP 요청
     * @return 가맹점 ID, 없으면 {@code null}
     */
    private String extractMerchantId(CachedBodyHttpServletRequest request) {
        String merchantId = request.getParameter("merchantId");
        if (!StringUtils.hasText(merchantId)) merchantId = request.getParameter("merchant_id");

        if (!StringUtils.hasText(merchantId) && request.getContentType() != null && request.getContentType().contains("application/json")) {
            try {
                String body = new String(request.getCachedBody(), StandardCharsets.UTF_8);
                if (StringUtils.hasText(body)) {
                    JsonNode node = objectMapper.readTree(body);
                    if (node.has("merchant_id")) return node.get("merchant_id").asText();
                    if (node.has("merchantId")) return node.get("merchantId").asText();
                }
            } catch (Exception e) {
                log.warn("[Trace ID] JSON Body 파싱 실패. 랜덤 아이디로 대체합니다.");
            }
        }
        return merchantId;
    }

    /**
     * JSON 구조를 유지한 민감정보 마스킹 및 파싱 실패 시 문자열 기준 처리.
     *
     * @param rawPayload 원본 페이로드 문자열
     * @return 로그 기록용 페이로드
     */
    private String getMaskedJsonPayload(String rawPayload) {
        if (!StringUtils.hasText(rawPayload)) return rawPayload;
        try {
            Map<String, Object> map = objectMapper.readValue(rawPayload, new TypeReference<>() {});
            return objectMapper.writeValueAsString(MaskingUtil.logMasking(map));
        } catch (Exception e) {
            return MaskingUtil.logMasking(rawPayload, "&");
        }
    }

    /**
     * 요청 형식에 따른 본문·Form 파라미터 추출 및 민감정보 마스킹.
     *
     * @param request 캐싱된 HTTP 요청 래퍼
     * @return 로그 기록용 마스킹 페이로드
     */
    private String getMaskedRequestPayload(CachedBodyHttpServletRequest request) {
        String rawRequestBody = new String(request.getCachedBody(), StandardCharsets.UTF_8);
        if (StringUtils.hasText(rawRequestBody)) {
            return getMaskedJsonPayload(rawRequestBody);
        }

        if (!request.getParameterMap().isEmpty()) {
            String parameterPayload = request.getParameterMap().entrySet().stream()
                    .map(entry -> entry.getKey() + "=" + String.join(",", Arrays.asList(entry.getValue())))
                    .collect(Collectors.joining("&"));
            return MaskingUtil.logMasking(parameterPayload, "&");
        }

        return MaskingUtil.logMasking(request.getQueryString(), "&");
    }

}
