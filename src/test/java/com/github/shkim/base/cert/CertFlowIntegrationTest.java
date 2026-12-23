package com.github.shkim.base.cert;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.shkim.base.noti.dto.NotiRequests;
import com.github.shkim.base.noti.domain.NotiOutbox;
import com.github.shkim.base.noti.mapper.NotiMapper;
import com.github.shkim.base.noti.service.ExternalNotiClient;
import com.github.shkim.base.noti.service.NotiOutboxService;
import com.github.shkim.base.common.security.ApiKeyHasher;
import com.github.shkim.base.common.security.ApiKeyRevocationReason;
import com.github.shkim.base.common.security.IssuedApiKey;
import com.github.shkim.base.common.security.MerchantApiKeyLifecycleService;
import com.github.shkim.base.common.security.MerchantCredentialService;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Set;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "health.check.file.path=build/test-l4check.txt")
@AutoConfigureMockMvc
@ActiveProfiles("local")
class CertFlowIntegrationTest {

    private static final String AUTHORIZATION = "Bearer sec_test_abc123";
    private static final String TEST_ORDER_ID = "INTEGRATION-CERT-001";
    private static final Path HEALTH_FILE = Path.of("build/test-l4check.txt");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @Autowired
    private ExternalNotiClient externalNotiClient;

    @Autowired
    private NotiMapper notiMapper;

    @Autowired
    private NotiOutboxService notiOutboxService;

    @Autowired
    private MerchantApiKeyLifecycleService apiKeyLifecycleService;

    @Autowired
    private MerchantCredentialService merchantCredentialService;

    @Autowired
    private ApiKeyHasher apiKeyHasher;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM payment_history WHERE order_id LIKE 'INTEGRATION-%'");
        jdbcTemplate.update("DELETE FROM noti_history WHERE order_id LIKE 'INTEGRATION-%'");
        jdbcTemplate.update("DELETE FROM merchant_api_key_event WHERE key_id LIKE 'KEY_%' OR key_id LIKE 'INTEGRATION-%'");
        jdbcTemplate.update("DELETE FROM merchant_api_key WHERE key_id LIKE 'KEY_%' OR key_id LIKE 'INTEGRATION-%'");
        Set<String> sessionKeys = redisTemplate.keys("payment:session:*");
        if (sessionKeys != null && !sessionKeys.isEmpty()) {
            redisTemplate.delete(sessionKeys);
        }
        Set<String> idempotencyKeys = redisTemplate.keys("idempotency:*");
        if (idempotencyKeys != null && !idempotencyKeys.isEmpty()) {
            redisTemplate.delete(idempotencyKeys);
        }
        circuitBreakerRegistry.circuitBreaker("externalApi").reset();
        try {
            Files.deleteIfExists(HEALTH_FILE);
        } catch (Exception e) {
            throw new IllegalStateException("테스트 헬스체크 파일을 정리할 수 없습니다.", e);
        }
    }

    @Test
    @DisplayName("인증된 가맹점은 세션 생성부터 결제 승인까지 완료한다")
    void completesPaymentFlow() throws Exception {
        String sessionId = createSession("TEST_M001", TEST_ORDER_ID);

        mockMvc.perform(get("/cert/payment").param("sessionId", sessionId))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/cert/approve")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("sessionId", sessionId)
                        .param("Idempotency-Key", sessionId)
                        .param("cardNo", "4111111111111111")
                        .param("expiry", "1228")
                        .param("pwd2Digit", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resCd").value("0000"));

        // 세션은 이미 삭제됐지만 같은 요청은 저장된 완료 응답을 그대로 반환
        mockMvc.perform(post("/api/v1/cert/approve")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("sessionId", sessionId)
                        .param("Idempotency-Key", sessionId)
                        .param("cardNo", "4111111111111111")
                        .param("expiry", "1228")
                        .param("pwd2Digit", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resCd").value("0000"))
                .andExpect(jsonPath("$.data").value("http://localhost:3000/callback"));

        String encryptedCardNo = jdbcTemplate.queryForObject(
                "SELECT card_no FROM payment_history WHERE merchant_id = ? AND order_id = ?",
                String.class, "TEST_M001", TEST_ORDER_ID);
        assertThat(encryptedCardNo)
                .startsWith("v1:")
                .doesNotContain("4111111111111111");
        Integer paymentCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment_history WHERE merchant_id = ? AND order_id = ?",
                Integer.class, "TEST_M001", TEST_ORDER_ID);
        assertThat(paymentCount).isEqualTo(1);
        Integer outboxCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM noti_history WHERE merchant_id = ? AND order_id = ?",
                Integer.class, "TEST_M001", TEST_ORDER_ID);
        assertThat(outboxCount).isEqualTo(1);
    }

    @Test
    @DisplayName("API 키가 없거나 유효하지 않으면 세션 생성을 거부한다")
    void rejectsUnauthenticatedSessionCreation() throws Exception {
        String body = sessionRequest("TEST_M001", TEST_ORDER_ID);

        mockMvc.perform(post("/api/v1/cert/session")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/cert/session")
                        .header("Authorization", "Bearer invalid-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("API 키를 교체하면 유예기간 동안 구 키와 신 키를 함께 사용하고 폐기 후 구 키를 거부한다")
    void rotatesAndRevokesMerchantApiKey() throws Exception {
        IssuedApiKey current = apiKeyLifecycleService.issue("TEST_M001", Duration.ofDays(30));

        // 발급된 원문 키가 실제 인증 필터를 통과하는지 확인한다.
        mockMvc.perform(post("/api/v1/cert/session")
                        .header("Authorization", "Bearer " + current.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionRequest("TEST_M001", "INTEGRATION-KEY-001")))
                .andExpect(status().isOk());

        IssuedApiKey replacement = apiKeyLifecycleService.rotate(
                "TEST_M001", current.keyId(), Duration.ofDays(30), Duration.ofMinutes(10));

        assertThat(merchantCredentialService.authenticate(current.apiKey())).contains("TEST_M001");
        assertThat(merchantCredentialService.authenticate(replacement.apiKey())).contains("TEST_M001");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT secret_key_hash FROM merchant_api_key WHERE key_id = ?",
                String.class, replacement.keyId()))
                .isEqualTo(apiKeyHasher.hash(replacement.apiKey()))
                .isNotEqualTo(replacement.apiKey());

        apiKeyLifecycleService.revoke(
                "TEST_M001", current.keyId(), ApiKeyRevocationReason.MERCHANT_REQUEST);

        assertThat(merchantCredentialService.authenticate(current.apiKey())).isEmpty();
        assertThat(merchantCredentialService.authenticate(replacement.apiKey())).contains("TEST_M001");
        Integer eventCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM merchant_api_key_event WHERE key_id = ?",
                Integer.class, current.keyId());
        assertThat(eventCount).isEqualTo(3);
    }

    @Test
    @DisplayName("만료된 API 키는 해시가 일치해도 인증하지 않는다")
    void rejectsExpiredMerchantApiKey() {
        String rawApiKey = "bp_expired-integration-key";
        jdbcTemplate.update(
                "INSERT INTO merchant_api_key "
                        + "(key_id, merchant_id, secret_key_hash, status, issued_at, expires_at) "
                        + "VALUES (?, ?, ?, 'ACTIVE', DATEADD('DAY', -2, CURRENT_TIMESTAMP), "
                        + "DATEADD('DAY', -1, CURRENT_TIMESTAMP))",
                "INTEGRATION_EXPIRED_KEY", "TEST_M001", apiKeyHasher.hash(rawApiKey));

        assertThat(merchantCredentialService.authenticate(rawApiKey)).isEmpty();
    }

    @Test
    @DisplayName("인증 가맹점과 요청 가맹점이 다르면 접근을 거부한다")
    void rejectsDifferentMerchant() throws Exception {
        mockMvc.perform(post("/api/v1/cert/session")
                        .header("Authorization", AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionRequest("OTHER_MERCHANT", TEST_ORDER_ID)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.res_cd").value("4030"));
    }

    @Test
    @DisplayName("결제 세션과 멱등성 키가 다르면 승인을 거부한다")
    void rejectsMismatchedIdempotencyKey() throws Exception {
        String sessionId = createSession("TEST_M001", TEST_ORDER_ID);

        mockMvc.perform(post("/api/v1/cert/approve")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("sessionId", sessionId)
                        .param("Idempotency-Key", "different-key")
                        .param("cardNo", "4111111111111111")
                        .param("expiry", "1228")
                        .param("pwd2Digit", "12"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("카드 입력 형식이 올바르지 않으면 승인을 거부한다")
    void rejectsInvalidCardInput() throws Exception {
        String sessionId = createSession("TEST_M001", TEST_ORDER_ID);

        mockMvc.perform(post("/api/v1/cert/approve")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("sessionId", sessionId)
                        .param("Idempotency-Key", sessionId)
                        .param("cardNo", "1234")
                        .param("expiry", "1399")
                        .param("pwd2Digit", "ab"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.res_cd").value("4001"));
    }

    @Test
    @DisplayName("존재하지 않거나 만료된 세션은 승인을 거부한다")
    void rejectsMissingSession() throws Exception {
        mockMvc.perform(post("/api/v1/cert/approve")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("sessionId", "expired-session")
                        .param("Idempotency-Key", "expired-session")
                        .param("cardNo", "4111111111111111")
                        .param("expiry", "1228")
                        .param("pwd2Digit", "12"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("멱등성 키가 없으면 승인을 거부한다")
    void rejectsMissingIdempotencyKey() throws Exception {
        String sessionId = createSession("TEST_M001", TEST_ORDER_ID);

        mockMvc.perform(post("/api/v1/cert/approve")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("sessionId", sessionId)
                        .param("cardNo", "4111111111111111")
                        .param("expiry", "1228")
                        .param("pwd2Digit", "12"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("같은 가맹점 주문을 다시 승인하면 409를 반환한다")
    void rejectsDuplicateOrder() throws Exception {
        String firstSessionId = createSession("TEST_M001", TEST_ORDER_ID);
        approve(firstSessionId).andExpect(status().isOk());

        String secondSessionId = createSession("TEST_M001", TEST_ORDER_ID);
        approve(secondSessionId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.res_cd").value("4090"));
    }

    @Test
    @DisplayName("동일한 멱등성 키의 동시 승인 요청은 결제 원장을 한 번만 저장한다")
    void preventsConcurrentDuplicateApproval() throws Exception {
        String orderId = "INTEGRATION-CONCURRENT-001";
        String sessionId = createSession("TEST_M001", orderId);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            // 두 요청이 Redis의 SETNX 구간에 최대한 동시에 진입하도록 시작 시점을 맞춘다.
            List<Future<Integer>> responses = List.of(
                    executor.submit(() -> concurrentApprove(sessionId, ready, start)),
                    executor.submit(() -> concurrentApprove(sessionId, ready, start))
            );
            ready.await();
            start.countDown();

            List<Integer> statuses = responses.stream().map(this::getFuture).toList();
            assertThat(statuses).allMatch(status -> status == 200 || status == 409);
            assertThat(statuses).contains(200);
        } finally {
            executor.shutdownNow();
        }

        Integer paymentCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment_history WHERE merchant_id = ? AND order_id = ?",
                Integer.class, "TEST_M001", orderId);
        Integer outboxCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM noti_history WHERE merchant_id = ? AND order_id = ?",
                Integer.class, "TEST_M001", orderId);
        assertThat(paymentCount).isEqualTo(1);
        assertThat(outboxCount).isEqualTo(1);
    }

    @Test
    @DisplayName("통지 lease가 만료되기 전에는 중복 선점할 수 없고 만료 후에는 재선점한다")
    void reclaimsExpiredNotificationLease() {
        NotiOutbox outbox = insertOutbox("INTEGRATION-LEASE-001");

        assertThat(notiOutboxService.claim(outbox.getSeq())).isTrue();
        assertThat(notiOutboxService.claim(outbox.getSeq())).isFalse();

        // 작업자가 중단된 상황을 재현하기 위해 lease 만료 시각을 과거로 이동한다.
        jdbcTemplate.update(
                "UPDATE noti_history SET next_attempt_at = DATEADD('SECOND', -1, CURRENT_TIMESTAMP) WHERE seq = ?",
                outbox.getSeq());
        assertThat(notiOutboxService.claim(outbox.getSeq())).isTrue();
    }

    @Test
    @DisplayName("최대 실패 횟수에 도달한 통지는 자동 재시도 대상에서 제외한다")
    void stopsRetryAfterMaximumAttempts() {
        NotiOutbox outbox = insertOutbox("INTEGRATION-RETRY-LIMIT-001");
        jdbcTemplate.update(
                "UPDATE noti_history SET delivery_status = 'FAILED', failure_count = 5, "
                        + "next_attempt_at = DATEADD('SECOND', -1, CURRENT_TIMESTAMP) WHERE seq = ?",
                outbox.getSeq());

        assertThat(notiOutboxService.findRetryableIds()).doesNotContain(outbox.getSeq());
        assertThat(notiOutboxService.claim(outbox.getSeq())).isFalse();
    }

    @Test
    @DisplayName("헬스체크 파일과 DB 상태에 따라 503 또는 200을 반환한다")
    void checksHealthFileAndDatabase() throws Exception {
        Files.deleteIfExists(HEALTH_FILE);
        mockMvc.perform(get("/health"))
                .andExpect(status().isServiceUnavailable());

        Files.createDirectories(HEALTH_FILE.getParent());
        Files.createFile(HEALTH_FILE);
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("같은 IP의 조회 API가 초당 제한을 초과하면 429를 반환한다")
    void appliesDistributedRateLimit() throws Exception {
        String inquiryBody = "{\"merchantId\":\"TEST_M001\",\"orderId\":\"ORD202603230001\"}";
        boolean rateLimited = false;

        for (int i = 0; i < 30; i++) {
            MvcResult result = mockMvc.perform(post("/api/v1/inquiry/payment")
                            .header("Authorization", AUTHORIZATION)
                            .header("X-Forwarded-For", "198.51.100.77")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(inquiryBody))
                    .andReturn();
            if (result.getResponse().getStatus() == 429) {
                rateLimited = true;
                break;
            }
        }

        assertThat(rateLimited).isTrue();
    }

    @Test
    @DisplayName("local 허용 출처만 CORS 사전 요청을 통과시킨다")
    void appliesProfileBasedCorsPolicy() throws Exception {
        mockMvc.perform(options("/api/v1/inquiry/payment")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));

        mockMvc.perform(options("/api/v1/inquiry/payment")
                        .header("Origin", "https://malicious.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("외부 통지 실패가 누적되면 Circuit Breaker가 열린다")
    void opensCircuitBreakerAfterNotificationFailures() throws Exception {
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker("externalApi");
        NotiRequests.SendReq request = new NotiRequests.SendReq(
                "TEST_M001", "INTEGRATION-NOTI-CB", new BigDecimal("1000"), "SUCCESS");

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> externalNotiClient.callExternalApi(request))
                    .isInstanceOf(RuntimeException.class);
        }

        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    private String createSession(String merchantId, String orderId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/cert/session")
                        .header("Authorization", AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionRequest(merchantId, orderId)))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Trace-Id"))
                .andReturn();

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        return response.get("data").asText();
    }

    private ResultActions approve(String sessionId) throws Exception {
        return mockMvc.perform(post("/api/v1/cert/approve")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("sessionId", sessionId)
                .param("Idempotency-Key", sessionId)
                .param("cardNo", "4111111111111111")
                .param("expiry", "1228")
                .param("pwd2Digit", "12"));
    }

    private int concurrentApprove(String sessionId, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        start.await();
        return approve(sessionId).andReturn().getResponse().getStatus();
    }

    private int getFuture(Future<Integer> future) {
        try {
            return future.get();
        } catch (Exception e) {
            throw new IllegalStateException("동시 승인 결과를 확인할 수 없습니다.", e);
        }
    }

    private NotiOutbox insertOutbox(String orderId) {
        NotiOutbox outbox = NotiOutbox.pending(new NotiRequests.SendReq(
                "TEST_M001", orderId, new BigDecimal("1000"), "SUCCESS"));
        assertThat(notiMapper.insertNotiHistory(outbox)).isEqualTo(1);
        assertThat(outbox.getSeq()).isNotNull();
        return outbox;
    }

    private String sessionRequest(String merchantId, String orderId) throws Exception {
        return objectMapper.writeValueAsString(new SessionRequest(
                merchantId,
                orderId,
                1_000,
                "통합 테스트 상품",
                "http://localhost:3000/callback"
        ));
    }

    private record SessionRequest(
            String merchantId,
            String orderId,
            int amount,
            String productName,
            String returnUrl
    ) {
    }

}
