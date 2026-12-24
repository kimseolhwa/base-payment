package com.github.shkim.base.common.aspect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.shkim.base.common.exception.IdempotencyException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import com.github.shkim.base.common.filter.CachedBodyHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class IdempotencyAspectTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private ProceedingJoinPoint joinPoint;

    private IdempotencyAspect aspect;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        aspect = new IdempotencyAspect(redisTemplate, new ObjectMapper(), "test-hmac-key");
        request = paymentRequest("4111111111111111");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("멱등성 키가 없으면 요청을 거부한다")
    void rejectsMissingKey() {
        request.removeHeader("Idempotency-Key");

        assertThatThrownBy(() -> aspect.checkIdempotency(joinPoint))
                .isInstanceOf(IdempotencyException.class);
    }

    @Test
    @DisplayName("동일한 요청이 처리 중이면 중복 실행을 거부한다")
    void rejectsProcessingRequest() {
        AtomicReference<String> store = configureStore();
        given(valueOperations.setIfAbsent(anyString(), anyString(), eq(Duration.ofMinutes(1))))
                .willAnswer(invocation -> {
                    store.set(invocation.getArgument(1));
                    return false;
                });

        assertThatThrownBy(() -> aspect.checkIdempotency(joinPoint))
                .isInstanceOf(IdempotencyException.class)
                .hasMessageContaining("처리 중");
    }

    @Test
    @DisplayName("완료된 동일 요청은 비즈니스 로직을 재실행하지 않고 저장 응답을 반환한다")
    void replaysCompletedResponse() throws Throwable {
        configureSuccessfulStore();
        given(joinPoint.proceed()).willReturn(ResponseEntity.ok(Map.of(
                "resCd", "0000",
                "data", "http://localhost:3000/callback")));

        Object first = aspect.checkIdempotency(joinPoint);
        Object replay = aspect.checkIdempotency(joinPoint);

        assertThat(first).isInstanceOf(ResponseEntity.class);
        assertThat(replay).isInstanceOf(ResponseEntity.class);
        ResponseEntity<?> replayResponse = (ResponseEntity<?>) replay;
        assertThat(replayResponse.getStatusCode().value()).isEqualTo(200);
        JsonNode replayBody = (JsonNode) replayResponse.getBody();
        assertThat(replayBody.get("resCd").asText()).isEqualTo("0000");
        verify(joinPoint, times(1)).proceed();
    }

    @Test
    @DisplayName("같은 멱등성 키에 다른 요청 데이터가 들어오면 거부한다")
    void rejectsChangedRequestPayload() throws Throwable {
        configureSuccessfulStore();
        given(joinPoint.proceed()).willReturn(ResponseEntity.ok(Map.of("resCd", "0000")));
        aspect.checkIdempotency(joinPoint);

        request = paymentRequest("5555555555554444");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertThatThrownBy(() -> aspect.checkIdempotency(joinPoint))
                .isInstanceOf(IdempotencyException.class)
                .hasMessageContaining("다른 요청 데이터");
        verify(joinPoint, times(1)).proceed();
    }

    @Test
    @DisplayName("실패한 요청은 상태를 삭제하여 같은 키로 재시도할 수 있다")
    void allowsRetryAfterFailure() throws Throwable {
        AtomicReference<String> store = configureSuccessfulStore();
        given(joinPoint.proceed())
                .willThrow(new IllegalStateException("temporary failure"))
                .willReturn(ResponseEntity.ok(Map.of("resCd", "0000")));

        assertThatThrownBy(() -> aspect.checkIdempotency(joinPoint))
                .isInstanceOf(IllegalStateException.class);

        Object retried = aspect.checkIdempotency(joinPoint);

        assertThat(retried).isInstanceOf(ResponseEntity.class);
        verify(joinPoint, times(2)).proceed();
        verify(redisTemplate).execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(), anyList(), any());
    }

    @Test
    @DisplayName("비즈니스 성공 후 응답 캐시 저장이 실패해도 성공 응답을 반환한다")
    void returnsBusinessResultWhenResponseCacheFails() throws Throwable {
        AtomicReference<String> store = configureStore();
        given(valueOperations.setIfAbsent(anyString(), anyString(), eq(Duration.ofMinutes(1))))
                .willAnswer(invocation -> {
                    store.set(invocation.getArgument(1));
                    return true;
                });
        doThrow(new IllegalStateException("redis write failure"))
                .when(redisTemplate).execute(
                        org.mockito.ArgumentMatchers.<RedisScript<Long>>any(), anyList(), any(), any(), any());
        ResponseEntity<Map<String, String>> response = ResponseEntity.ok(Map.of("resCd", "0000"));
        given(joinPoint.proceed()).willReturn(response);

        assertThat(aspect.checkIdempotency(joinPoint)).isSameAs(response);
        assertThat(store.get()).contains("PROCESSING");
    }

    @Test
    @DisplayName("JSON 필드 순서가 달라도 같은 요청으로 처리하고 값이 바뀌면 거부한다")
    void comparesCanonicalJsonBody() throws Throwable {
        configureSuccessfulStore();
        given(joinPoint.proceed()).willReturn(ResponseEntity.ok(Map.of("resCd", "0000")));

        setJsonRequest("{\"merchantId\":\"TEST_M001\",\"amount\":1000}");
        aspect.checkIdempotency(joinPoint);

        setJsonRequest("{\"amount\":1000,\"merchantId\":\"TEST_M001\"}");
        assertThat(aspect.checkIdempotency(joinPoint)).isInstanceOf(ResponseEntity.class);

        setJsonRequest("{\"amount\":2000,\"merchantId\":\"TEST_M001\"}");
        assertThatThrownBy(() -> aspect.checkIdempotency(joinPoint))
                .isInstanceOf(IdempotencyException.class)
                .hasMessageContaining("다른 요청 데이터");
        verify(joinPoint, times(1)).proceed();
    }

    @Test
    @DisplayName("민감한 폼 원문은 Redis 멱등성 레코드에 저장하지 않는다")
    void doesNotStoreSensitiveRequestData() throws Throwable {
        AtomicReference<String> store = configureSuccessfulStore();
        given(joinPoint.proceed()).willReturn(ResponseEntity.ok(Map.of("resCd", "0000")));

        aspect.checkIdempotency(joinPoint);

        assertThat(store.get())
                .doesNotContain("4111111111111111")
                .doesNotContain("1228")
                .doesNotContain("pwd2Digit");
    }

    @Test
    @DisplayName("TTL 만료 후 새 소유자가 선점하면 이전 요청은 상태를 덮어쓰지 않는다")
    void staleOwnerCannotOverwriteNewOwner() throws Throwable {
        AtomicReference<String> store = configureSuccessfulStore();
        given(joinPoint.proceed()).willAnswer(invocation -> {
            JsonNode current = new ObjectMapper().readTree(store.get());
            store.set(new ObjectMapper().writeValueAsString(Map.of(
                    "state", "PROCESSING",
                    "fingerprint", current.get("fingerprint").asText(),
                    "ownerToken", "new-owner")));
            return ResponseEntity.ok(Map.of("resCd", "0000"));
        });

        Object result = aspect.checkIdempotency(joinPoint);

        assertThat(result).isInstanceOf(ResponseEntity.class);
        assertThat(store.get()).contains("new-owner").contains("PROCESSING");
    }

    private AtomicReference<String> configureSuccessfulStore() {
        AtomicReference<String> store = configureStore();
        given(valueOperations.setIfAbsent(anyString(), anyString(), eq(Duration.ofMinutes(1))))
                .willAnswer(invocation -> {
                    if (store.get() != null) {
                        return false;
                    }
                    store.set(invocation.getArgument(1));
                    return true;
                });
        given(redisTemplate.execute(
                org.mockito.ArgumentMatchers.<RedisScript<Long>>any(), anyList(), any(), any(), any()))
                .willAnswer(invocation -> {
                    JsonNode current = new ObjectMapper().readTree(store.get());
                    String ownerToken = invocation.getArgument(2);
                    if (current == null || !ownerToken.equals(current.path("ownerToken").asText())) {
                        return 0L;
                    }
                    store.set(invocation.getArgument(3));
                    return 1L;
                });
        lenient().when(redisTemplate.execute(
                        org.mockito.ArgumentMatchers.<RedisScript<Long>>any(), anyList(), any()))
                .thenAnswer(invocation -> {
                    JsonNode current = store.get() == null ? null : new ObjectMapper().readTree(store.get());
                    String ownerToken = invocation.getArgument(2);
                    if (current == null || !ownerToken.equals(current.path("ownerToken").asText())) {
                        return 0L;
                    }
                    store.set(null);
                    return 1L;
                });
        return store;
    }

    private AtomicReference<String> configureStore() {
        AtomicReference<String> store = new AtomicReference<>();
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.get(anyString())).willAnswer(invocation -> store.get());
        return store;
    }

    private MockHttpServletRequest paymentRequest(String cardNo) {
        MockHttpServletRequest paymentRequest = new MockHttpServletRequest("POST", "/api/v1/cert/approve");
        paymentRequest.addHeader("Idempotency-Key", "session-1");
        paymentRequest.addParameter("sessionId", "session-1");
        paymentRequest.addParameter("cardNo", cardNo);
        paymentRequest.addParameter("expiry", "1228");
        paymentRequest.addParameter("pwd2Digit", "12");
        return paymentRequest;
    }

    private void setJsonRequest(String body) throws Exception {
        MockHttpServletRequest jsonRequest = new MockHttpServletRequest("POST", "/api/v1/json-test");
        jsonRequest.addHeader("Idempotency-Key", "json-key");
        jsonRequest.setContentType("application/json");
        jsonRequest.setContent(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        CachedBodyHttpServletRequest cachedRequest = new CachedBodyHttpServletRequest(jsonRequest);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(cachedRequest));
    }
}
