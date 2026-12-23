package com.github.shkim.base.common.aspect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.shkim.base.common.exception.IdempotencyException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Idempotent 애노테이션이 부여된 API의 처리 상태와 성공 응답을 Redis에 저장.
 */
@Aspect
@Component
@Slf4j
@RequiredArgsConstructor
public class IdempotencyAspect {

    private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    private static final String KEY_PREFIX = "idempotency:";
    private static final Duration PROCESSING_TTL = Duration.ofMinutes(1);
    private static final Duration COMPLETED_TTL = Duration.ofHours(24);
    private static final int MAX_KEY_LENGTH = 128;

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Around("@annotation(com.github.shkim.base.common.annotation.Idempotent)")
    public Object checkIdempotency(ProceedingJoinPoint joinPoint) throws Throwable {
        HttpServletRequest request = getCurrentHttpRequest();
        String idempotencyKey = resolveIdempotencyKey(request);
        String fingerprint = createRequestFingerprint(request);
        String redisKey = createRedisKey(request, idempotencyKey);

        String storedValue = redisTemplate.opsForValue().get(redisKey);
        if (StringUtils.hasText(storedValue)) {
            return handleExistingRecord(storedValue, fingerprint);
        }

        IdempotencyRecord processing = IdempotencyRecord.processing(fingerprint);
        Boolean acquired = redisTemplate.opsForValue()
                .setIfAbsent(redisKey, serialize(processing), PROCESSING_TTL);

        if (!Boolean.TRUE.equals(acquired)) {
            String concurrentValue = redisTemplate.opsForValue().get(redisKey);
            if (StringUtils.hasText(concurrentValue)) {
                return handleExistingRecord(concurrentValue, fingerprint);
            }
            throw new IdempotencyException("요청 처리 상태를 확인할 수 없습니다. 다시 시도해 주세요.");
        }

        Object result;
        try {
            result = joinPoint.proceed();
        } catch (Throwable throwable) {
            // 실패 요청은 상태를 제거하여 같은 멱등성 키로 재시도할 수 있도록 허용
            redisTemplate.delete(redisKey);
            throw throwable;
        }

        // 비즈니스 처리가 끝난 뒤 캐시 저장에 실패하면 PROCESSING 상태를 유지하여 즉시 중복 실행되지 않도록 방어
        IdempotencyRecord completed = createCompletedRecord(fingerprint, result);
        redisTemplate.opsForValue().set(redisKey, serialize(completed), COMPLETED_TTL);
        return result;
    }

    private Object handleExistingRecord(String storedValue, String fingerprint) {
        IdempotencyRecord record = deserialize(storedValue);
        if (!fingerprint.equals(record.fingerprint())) {
            throw new IdempotencyException("동일한 멱등성 키가 다른 요청 데이터에 사용되었습니다.");
        }

        if (IdempotencyState.PROCESSING == record.state()) {
            throw new IdempotencyException("동일한 요청이 처리 중입니다.");
        }

        if (IdempotencyState.COMPLETED == record.state()) {
            return restoreResponse(record);
        }

        throw new IdempotencyException("알 수 없는 멱등성 처리 상태입니다.");
    }

    private IdempotencyRecord createCompletedRecord(String fingerprint, Object result) {
        if (!(result instanceof ResponseEntity<?> responseEntity)) {
            throw new IllegalStateException("@Idempotent 메서드는 ResponseEntity를 반환해야 합니다.");
        }

        try {
            String body = objectMapper.writeValueAsString(responseEntity.getBody());
            MediaType contentType = responseEntity.getHeaders().getContentType();
            return IdempotencyRecord.completed(
                    fingerprint,
                    responseEntity.getStatusCode().value(),
                    body,
                    contentType == null ? MediaType.APPLICATION_JSON_VALUE : contentType.toString());
        } catch (Exception e) {
            throw new IllegalStateException("멱등성 응답 저장에 실패했습니다.", e);
        }
    }

    private ResponseEntity<JsonNode> restoreResponse(IdempotencyRecord record) {
        try {
            JsonNode body = objectMapper.readTree(record.responseBody());
            return ResponseEntity.status(record.statusCode())
                    .contentType(MediaType.parseMediaType(record.contentType()))
                    .body(body);
        } catch (Exception e) {
            throw new IllegalStateException("멱등성 응답 복원에 실패했습니다.", e);
        }
    }

    private String resolveIdempotencyKey(HttpServletRequest request) {
        String idempotencyKey = request.getHeader(IDEMPOTENCY_HEADER);
        if (!StringUtils.hasText(idempotencyKey)) {
            idempotencyKey = request.getParameter(IDEMPOTENCY_HEADER);
        }

        if (!StringUtils.hasText(idempotencyKey)) {
            throw new IdempotencyException("멱등성 키(Idempotency-Key)가 누락되었습니다.");
        }
        if (idempotencyKey.length() > MAX_KEY_LENGTH) {
            throw new IdempotencyException("멱등성 키는 128자를 초과할 수 없습니다.");
        }
        return idempotencyKey;
    }

    private String createRedisKey(HttpServletRequest request, String idempotencyKey) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String owner = authentication != null && authentication.isAuthenticated()
                ? authentication.getName()
                : request.getParameter("sessionId");
        if (!StringUtils.hasText(owner)) {
            owner = "anonymous";
        }

        String scope = owner + "|" + request.getMethod() + "|" + request.getRequestURI() + "|" + idempotencyKey;
        return KEY_PREFIX + sha256(scope);
    }

    private String createRequestFingerprint(HttpServletRequest request) {
        Map<String, String[]> sortedParameters = new TreeMap<>(request.getParameterMap());
        sortedParameters.remove(IDEMPOTENCY_HEADER);
        String parameters = sortedParameters.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + Arrays.stream(entry.getValue()).sorted().collect(Collectors.joining(",")))
                .collect(Collectors.joining("&"));
        return sha256(request.getMethod() + "|" + request.getRequestURI() + "|" + parameters);
    }

    private String serialize(IdempotencyRecord record) {
        try {
            return objectMapper.writeValueAsString(record);
        } catch (Exception e) {
            throw new IllegalStateException("멱등성 상태 직렬화에 실패했습니다.", e);
        }
    }

    private IdempotencyRecord deserialize(String value) {
        try {
            return objectMapper.readValue(value, IdempotencyRecord.class);
        } catch (Exception e) {
            throw new IllegalStateException("멱등성 상태 역직렬화에 실패했습니다.", e);
        }
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 알고리즘을 사용할 수 없습니다.", e);
        }
    }

    private HttpServletRequest getCurrentHttpRequest() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            throw new IllegalStateException("HTTP 요청 컨텍스트를 찾을 수 없습니다.");
        }
        return attributes.getRequest();
    }

    private enum IdempotencyState {
        PROCESSING,
        COMPLETED
    }

    private record IdempotencyRecord(
            IdempotencyState state,
            String fingerprint,
            Integer statusCode,
            String responseBody,
            String contentType
    ) {
        private static IdempotencyRecord processing(String fingerprint) {
            return new IdempotencyRecord(IdempotencyState.PROCESSING, fingerprint, null, null, null);
        }

        private static IdempotencyRecord completed(
                String fingerprint,
                int statusCode,
                String responseBody,
                String contentType
        ) {
            return new IdempotencyRecord(
                    IdempotencyState.COMPLETED,
                    fingerprint,
                    statusCode,
                    responseBody,
                    contentType);
        }
    }
}
