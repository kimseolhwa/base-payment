package com.github.shkim.base.cert.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.shkim.base.cert.dto.CertRequests;
import com.github.shkim.base.cert.dto.CertResponse;
import com.github.shkim.base.cert.mapper.PaymentMapper;
import com.github.shkim.base.common.crypto.CryptoService;
import com.github.shkim.base.common.exception.DataNotFoundException;
import com.github.shkim.base.common.exception.IdempotencyException;
import com.github.shkim.base.common.exception.InvalidRequestException;
import com.github.shkim.base.common.exception.ResponseCode;
import com.github.shkim.base.common.util.MessageUtils;
import com.github.shkim.base.noti.dto.NotiRequests;
import com.github.shkim.base.noti.service.NotiService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.URI;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 결제 세션 발급·조회 및 모의 승인 처리.
 * 결제 원장과 통지 Outbox의 단일 DB 트랜잭션 저장 및 커밋 이후 Redis 세션 정리.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CertService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final MessageUtils messageUtils;
    private final PaymentMapper paymentMapper;
    private final NotiService notiService;
    private final CryptoService cryptoService;

    @Value("${app.payment.allowed-return-origins}")
    private String allowedReturnOrigins;

    private static final Duration SESSION_TTL = Duration.ofMinutes(5);
    private static final String SESSION_KEY_PREFIX = "payment:session:";

    /**
     * 가맹점 결제 요청 정보의 Redis 저장 및 결제창용 세션 ID 발급.
     */
    public CertResponse createPaymentSession(CertRequests.CreateSessionReq request) {
        validateReturnUrl(request.returnUrl());
        String sessionId = UUID.randomUUID().toString().replace("-", "");
        String redisKey = SESSION_KEY_PREFIX + sessionId;

        try {
            String sessionData = objectMapper.writeValueAsString(request);
            redisTemplate.opsForValue().set(redisKey, sessionData, SESSION_TTL);
            log.info("[Cert] 결제 세션 생성 완료 - merchantId: {}, orderId: {}",
                    request.merchantId(), request.orderId());
        } catch (JsonProcessingException e) {
            log.error("[Cert] 결제 세션 직렬화 실패", e);
            throw new RuntimeException("결제 세션 생성 중 오류가 발생했습니다.");
        }

        return CertResponse.builder()
                .resCd(ResponseCode.SUCCESS.getCode())
                .resMsg(messageUtils.getMessage(ResponseCode.SUCCESS.getMessageKey()))
                .data(sessionId)
                .build();
    }

    /**
     * 결제 세션 조회 및 만료·손상된 세션의 결제 진행 차단.
     */
    public CertRequests.CreateSessionReq getPaymentSession(String sessionId) {
        String redisKey = SESSION_KEY_PREFIX + sessionId;
        String sessionData = redisTemplate.opsForValue().get(redisKey);

        if (sessionData == null) {
            throw new DataNotFoundException("만료되었거나 유효하지 않은 결제 세션입니다.");
        }

        try {
            return objectMapper.readValue(sessionData, CertRequests.CreateSessionReq.class);
        } catch (JsonProcessingException e) {
            log.error("[Cert] 결제 세션 역직렬화 실패", e);
            throw new RuntimeException("결제 세션 데이터를 읽을 수 없습니다.");
        }
    }

    /**
     * 모의 결제 승인과 결제 원장·통지 Outbox의 동일 트랜잭션 저장.
     * 세션 ID와 멱등성 키 검증을 통한 결제창 발급 요청만 승인.
     */
    @Transactional
    public CertResponse approvePayment(CertRequests.ApprovePaymentReq request, String idempotencyKey) {
        if (!request.sessionId().equals(idempotencyKey)) {
            throw new IdempotencyException("결제 세션과 멱등성 키가 일치하지 않습니다.");
        }

        CertRequests.CreateSessionReq sessionData = getPaymentSession(request.sessionId());

        log.info("[Cert] 모의 승인 처리 - merchantId: {}, orderId: {}",
                sessionData.merchantId(), sessionData.orderId());
        String mockApprovalCode = "AP" + System.currentTimeMillis();

        String encryptedCardNo = cryptoService.encrypt("payment", request.cardNo());

        Map<String, Object> params = new HashMap<>();
        params.put("merchantId", sessionData.merchantId());
        params.put("orderId", sessionData.orderId());
        params.put("amount", sessionData.amount());
        params.put("approvalCode", mockApprovalCode);
        params.put("cardNo", encryptedCardNo);
        params.put("status", "SUCCESS");

        paymentMapper.insertPaymentHistory(params);

        // Outbox 저장 성공을 승인 트랜잭션 커밋 조건으로 사용
        NotiRequests.SendReq notiReq = new NotiRequests.SendReq(
                sessionData.merchantId(), sessionData.orderId(), sessionData.amount(), "SUCCESS"
        );
        notiService.processAndSendNoti(notiReq);
        deleteSessionAfterCommit(request.sessionId());

        return CertResponse.builder()
                .resCd(ResponseCode.SUCCESS.getCode())
                .resMsg(messageUtils.getMessage(ResponseCode.SUCCESS.getMessageKey()))
                .data(sessionData.returnUrl())
                .build();
    }

    private void deleteSessionAfterCommit(String sessionId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("결제 승인은 활성 트랜잭션에서 처리해야 합니다.");
        }

        // DB 롤백 시 세션 유실 방지를 위한 커밋 확정 후 Redis 삭제
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    redisTemplate.delete(SESSION_KEY_PREFIX + sessionId);
                } catch (RuntimeException e) {
                    // DB 커밋 이후 Redis 정리 실패 시 승인 결과 롤백 불가
                    log.warn("[Cert] 승인 완료 후 결제 세션 삭제 실패");
                }
            }
        });
    }

    private void validateReturnUrl(String returnUrl) {
        try {
            URI returnUri = URI.create(returnUrl);
            String returnOrigin = origin(returnUri);
            Set<String> allowedOrigins = Arrays.stream(this.allowedReturnOrigins.split(","))
                    .map(String::trim)
                    .filter(origin -> !origin.isEmpty())
                    .map(URI::create)
                    .map(this::origin)
                    .collect(Collectors.toSet());
            // 허용된 웹 애플리케이션 복귀를 위한 scheme, host, port 기준 비교
            if (!allowedOrigins.contains(returnOrigin)) {
                throw new InvalidRequestException("허용되지 않은 Return URL입니다.");
            }
        } catch (IllegalArgumentException e) {
            if (e instanceof InvalidRequestException invalidRequestException) {
                throw invalidRequestException;
            }
            throw new InvalidRequestException("Return URL 형식이 올바르지 않습니다.");
        }
    }

    private String origin(URI uri) {
        if (uri.getScheme() == null || uri.getHost() == null || uri.getUserInfo() != null) {
            throw new InvalidRequestException("Return URL 형식이 올바르지 않습니다.");
        }
        int port = uri.getPort();
        return uri.getScheme().toLowerCase() + "://" + uri.getHost().toLowerCase()
                + (port == -1 ? "" : ":" + port);
    }
}
