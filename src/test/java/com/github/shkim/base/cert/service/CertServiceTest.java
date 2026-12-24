package com.github.shkim.base.cert.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.shkim.base.cert.dto.CertRequests;
import com.github.shkim.base.cert.mapper.PaymentMapper;
import com.github.shkim.base.common.crypto.CryptoService;
import com.github.shkim.base.common.util.MessageUtils;
import com.github.shkim.base.noti.service.NotiService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class CertServiceTest {

    private static final String SESSION_ID = "session-1";
    private static final String SESSION_KEY = "payment:session:" + SESSION_ID;

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;
    @Mock
    private MessageUtils messageUtils;
    @Mock
    private PaymentMapper paymentMapper;
    @Mock
    private NotiService notiService;
    @Mock
    private CryptoService cryptoService;

    private CertService certService;

    @BeforeEach
    void setUp() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        certService = new CertService(
                redisTemplate, objectMapper, messageUtils, paymentMapper, notiService, cryptoService);
        CertRequests.CreateSessionReq session = new CertRequests.CreateSessionReq(
                "TEST_M001", "ORD001", new BigDecimal("1000"), "상품", "http://localhost:3000/callback");
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.get(SESSION_KEY)).willReturn(objectMapper.writeValueAsString(session));
        given(cryptoService.encrypt("payment", "4111111111111111")).willReturn("encrypted-card");
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("결제 세션은 DB 커밋 이후 삭제한다")
    void deletesSessionAfterCommit() {
        certService.approvePayment(request(), SESSION_ID);
        verify(redisTemplate, never()).delete(SESSION_KEY);

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit);

        verify(redisTemplate).delete(SESSION_KEY);
    }

    @Test
    @DisplayName("트랜잭션이 롤백되면 결제 세션을 삭제하지 않는다")
    void keepsSessionAfterRollback() {
        certService.approvePayment(request(), SESSION_ID);

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(synchronization -> synchronization.afterCompletion(
                        TransactionSynchronization.STATUS_ROLLED_BACK));

        verify(redisTemplate, never()).delete(SESSION_KEY);
    }

    @Test
    @DisplayName("커밋 후 Redis 세션 삭제 실패는 승인 결과에 영향을 주지 않는다")
    void ignoresSessionDeletionFailureAfterCommit() {
        certService.approvePayment(request(), SESSION_ID);
        doThrow(new IllegalStateException("redis unavailable")).when(redisTemplate).delete(SESSION_KEY);

        assertThatCode(() -> TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit))
                .doesNotThrowAnyException();
    }

    private CertRequests.ApprovePaymentReq request() {
        return new CertRequests.ApprovePaymentReq(
                SESSION_ID, "4111111111111111", "1228", "12");
    }
}
