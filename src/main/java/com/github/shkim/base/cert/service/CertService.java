package com.github.shkim.base.cert.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.shkim.base.cert.dto.CertRequests;
import com.github.shkim.base.cert.dto.CertResponse;
import com.github.shkim.base.cert.mapper.PaymentMapper;
import com.github.shkim.base.common.crypto.CryptoService;
import com.github.shkim.base.common.exception.DataNotFoundException;
import com.github.shkim.base.common.exception.IdempotencyException;
import com.github.shkim.base.common.exception.ResponseCode;
import com.github.shkim.base.common.util.MessageUtils;
import com.github.shkim.base.noti.dto.NotiRequests;
import com.github.shkim.base.noti.service.NotiService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * 결제 인증 및 세션 관리를 담당하는 서비스 클래스
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CertService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final MessageUtils messageUtils;
    private final PaymentMapper paymentMapper;
    private final NotiService notiService; // 비동기 노티 발송용
    private final CryptoService cryptoService;

    // 결제 세션 만료 시간 (5분)
    private static final Duration SESSION_TTL = Duration.ofMinutes(5);
    private static final String SESSION_KEY_PREFIX = "payment:session:";

    /**
     * 1. 결제 세션 생성
     */
    public CertResponse createPaymentSession(CertRequests.CreateSessionReq request) {
        String sessionId = UUID.randomUUID().toString().replace("-", "");
        String redisKey = SESSION_KEY_PREFIX + sessionId;

        try {
            String sessionData = objectMapper.writeValueAsString(request);
            redisTemplate.opsForValue().set(redisKey, sessionData, SESSION_TTL);
            
            log.info("[Cert] 결제 세션 생성 완료 - sessionId: {}, merchantId: {}", sessionId, request.merchantId());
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
     * 2. 결제 세션 조회 (UI 화면 렌더링 용도)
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
     * 3. 최종 결제 승인 처리
     * @param request 결제창에서 입력받은 폼 데이터 (sessionId 포함)
     * @return 승인 결과
     */
    @Transactional
    public CertResponse approvePayment(CertRequests.ApprovePaymentReq request, String idempotencyKey) {
        if (!request.sessionId().equals(idempotencyKey)) {
            throw new IdempotencyException("결제 세션과 멱등성 키가 일치하지 않습니다.");
        }

        // 1. Redis에서 원본 주문 정보 복원
        CertRequests.CreateSessionReq sessionData = getPaymentSession(request.sessionId());

        // 2. 가상의 PG사 연동 (카드 번호, 유효기간, 비밀번호 검증 등)
        log.info("[Cert] 가상 PG 승인 요청 진행 중... orderId: {}", sessionData.orderId());
        String mockApprovalCode = "AP" + System.currentTimeMillis(); // 가짜 승인번호 생성

        // 카드번호 암호화 (KMS 연동 모방)
        String encryptedCardNo = cryptoService.encrypt("payment", request.cardNo());

        // 3. 결제 원장(DB)에 승인 데이터 적재
        Map<String, Object> params = new HashMap<>();
        params.put("merchantId", sessionData.merchantId());
        params.put("orderId", sessionData.orderId());
        params.put("amount", sessionData.amount());
        params.put("approvalCode", mockApprovalCode);
        params.put("cardNo", encryptedCardNo);
        params.put("status", "SUCCESS");

        paymentMapper.insertPaymentHistory(params);

        // 4. 보안을 위해 사용된 Redis 세션 삭제 (일회성 보장)
        redisTemplate.delete(SESSION_KEY_PREFIX + request.sessionId());

        // 5. 비동기 노티 발송 (DB 트랜잭션과 무관하게 백그라운드 실행)
        CompletableFuture.runAsync(() -> {
            try {
                NotiRequests.SendReq notiReq = new NotiRequests.SendReq(
                        sessionData.merchantId(), sessionData.orderId(), sessionData.amount(), "SUCCESS"
                );
                notiService.processAndSendNoti(notiReq);
            } catch (Exception e) {
                log.error("[Cert] 비동기 노티 발송 실패", e);
            }
        });

        // 6. 결과 반환
        return CertResponse.builder()
                .resCd(ResponseCode.SUCCESS.getCode())
                .resMsg(messageUtils.getMessage(ResponseCode.SUCCESS.getMessageKey()))
                .data(sessionData.returnUrl()) // 프론트가 리다이렉트할 가맹점 콜백 URL 반환
                .build();
    }
}
