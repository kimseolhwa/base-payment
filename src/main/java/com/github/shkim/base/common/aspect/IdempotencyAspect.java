package com.github.shkim.base.common.aspect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.shkim.base.common.filter.CachedBodyHttpServletRequest;
import com.github.shkim.base.common.exception.IdempotencyException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * {@code @Idempotent} API의 처리 상태와 성공 응답을 Redis에 저장.
 * 요청 지문을 통한 요청 데이터 변경 감지 및 소유권 토큰을 통한 만료 작업의 상태 변경 방지.
 */
@Aspect
@Component
@Slf4j
public class IdempotencyAspect {

    private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    private static final String KEY_PREFIX = "idempotency:";
    private static final Duration PROCESSING_TTL = Duration.ofMinutes(1);
    private static final Duration COMPLETED_TTL = Duration.ofHours(24);
    private static final int MAX_KEY_LENGTH = 128;

    // TTL 만료 후 새 작업자의 레코드 덮어쓰기를 막기 위한 소유권 확인과 상태 변경의 원자적 처리
    private static final DefaultRedisScript<Long> COMPLETE_SCRIPT = new DefaultRedisScript<>("""
            local current = redis.call('GET', KEYS[1])
            if not current then return 0 end
            local record = cjson.decode(current)
            if record.state ~= 'PROCESSING' or record.ownerToken ~= ARGV[1] then return 0 end
            redis.call('SET', KEYS[1], ARGV[2], 'PX', ARGV[3])
            return 1
            """, Long.class);
    private static final DefaultRedisScript<Long> DELETE_SCRIPT = new DefaultRedisScript<>("""
            local current = redis.call('GET', KEYS[1])
            if not current then return 0 end
            local record = cjson.decode(current)
            if record.state ~= 'PROCESSING' or record.ownerToken ~= ARGV[1] then return 0 end
            redis.call('DEL', KEYS[1])
            return 1
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final byte[] hmacKey;

    public IdempotencyAspect(StringRedisTemplate redisTemplate,
                             ObjectMapper objectMapper,
                             @Value("${app.idempotency.hmac-key}") String hmacKey) {
        if (!StringUtils.hasText(hmacKey)) {
            throw new IllegalArgumentException("멱등성 요청 지문 HMAC 키가 필요합니다.");
        }
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.hmacKey = hmacKey.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 동일 요청의 중복 실행 차단 및 완료된 요청의 저장 HTTP 응답 반환.
     */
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

        // SET NX를 통한 최초 요청의 PROCESSING 상태 선점
        String ownerToken = UUID.randomUUID().toString();
        IdempotencyRecord processing = IdempotencyRecord.processing(fingerprint, ownerToken);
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
            deleteOwnedProcessingRecord(redisKey, ownerToken);
            throw throwable;
        }

        // 비즈니스 처리 완료 시점의 소유권 확인 후 완료 응답 저장
        IdempotencyRecord completed = createCompletedRecord(fingerprint, ownerToken, result);
        completeOwnedRecord(redisKey, ownerToken, completed);
        return result;
    }

    private void deleteOwnedProcessingRecord(String redisKey, String ownerToken) {
        try {
            redisTemplate.execute(DELETE_SCRIPT, List.of(redisKey), ownerToken);
        } catch (RuntimeException e) {
            // 비즈니스 예외 보존 및 TTL 이후 PROCESSING 키 만료
            log.warn("[Idempotency] 실패 요청 상태 정리 실패");
        }
    }

    private void completeOwnedRecord(String redisKey, String ownerToken, IdempotencyRecord completed) {
        try {
            Long updated = redisTemplate.execute(
                    COMPLETE_SCRIPT,
                    List.of(redisKey),
                    ownerToken,
                    serialize(completed),
                    String.valueOf(COMPLETED_TTL.toMillis()));
            if (!Long.valueOf(1L).equals(updated)) {
                log.warn("[Idempotency] 소유권이 만료되어 완료 응답을 저장하지 못했습니다.");
            }
        } catch (RuntimeException e) {
            // DB 커밋 결과와 Redis 응답 캐시의 원자적 처리 불가에 따른 성공 응답 유지
            log.warn("[Idempotency] 완료 응답 저장 실패. DB 제약조건으로 중복 승인을 방지합니다.");
        }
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

    private IdempotencyRecord createCompletedRecord(String fingerprint, String ownerToken, Object result) {
        if (!(result instanceof ResponseEntity<?> responseEntity)) {
            throw new IllegalStateException("@Idempotent 메서드는 ResponseEntity를 반환해야 합니다.");
        }

        try {
            String body = objectMapper.writeValueAsString(responseEntity.getBody());
            MediaType contentType = responseEntity.getHeaders().getContentType();
            return IdempotencyRecord.completed(
                    fingerprint,
                    ownerToken,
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

        // Redis 키와 로그의 원문 노출 방지를 위한 요청 범위 HMAC 변환
        String scope = owner + "|" + request.getMethod() + "|" + request.getRequestURI() + "|" + idempotencyKey;
        return KEY_PREFIX + hmacSha256(scope);
    }

    private String createRequestFingerprint(HttpServletRequest request) {
        // 의미가 같은 요청 비교를 위한 Form 파라미터 정렬 및 JSON 본문 정규화
        Map<String, String[]> sortedParameters = new TreeMap<>(request.getParameterMap());
        sortedParameters.remove(IDEMPOTENCY_HEADER);
        String parameters = sortedParameters.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + Arrays.stream(entry.getValue()).sorted().collect(Collectors.joining(",")))
                .collect(Collectors.joining("&"));
        String body = canonicalJsonBody(request);
        return hmacSha256(request.getMethod() + "|" + request.getRequestURI() + "|" + parameters + "|" + body);
    }

    private String canonicalJsonBody(HttpServletRequest request) {
        if (request.getContentType() == null
                || !request.getContentType().contains(MediaType.APPLICATION_JSON_VALUE)
                || !(request instanceof CachedBodyHttpServletRequest cachedRequest)
                || cachedRequest.getCachedBody().length == 0) {
            return "";
        }

        try {
            JsonNode body = objectMapper.readTree(cachedRequest.getCachedBody());
            return objectMapper.writeValueAsString(sortJson(body));
        } catch (Exception e) {
            throw new IdempotencyException("요청 본문을 비교할 수 없습니다.");
        }
    }

    private JsonNode sortJson(JsonNode node) {
        if (node.isObject()) {
            ObjectNode sorted = objectMapper.createObjectNode();
            Iterator<String> fields = node.fieldNames();
            TreeMap<String, JsonNode> values = new TreeMap<>();
            fields.forEachRemaining(name -> values.put(name, node.get(name)));
            values.forEach((name, value) -> sorted.set(name, sortJson(value)));
            return sorted;
        }
        if (node.isArray()) {
            ArrayNode sorted = objectMapper.createArrayNode();
            node.forEach(value -> sorted.add(sortJson(value)));
            return sorted;
        }
        return node;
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

    private String hmacSha256(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("요청 지문 생성에 실패했습니다.", e);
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
            String ownerToken,
            Integer statusCode,
            String responseBody,
            String contentType
    ) {
        private static IdempotencyRecord processing(String fingerprint, String ownerToken) {
            return new IdempotencyRecord(IdempotencyState.PROCESSING, fingerprint, ownerToken, null, null, null);
        }

        private static IdempotencyRecord completed(
                String fingerprint,
                String ownerToken,
                int statusCode,
                String responseBody,
                String contentType
        ) {
            return new IdempotencyRecord(
                    IdempotencyState.COMPLETED,
                    fingerprint,
                    ownerToken,
                    statusCode,
                    responseBody,
                    contentType);
        }
    }
}
