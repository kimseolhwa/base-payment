package com.github.shkim.base.cert.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.shkim.base.cert.dto.CertRequests;
import com.github.shkim.base.cert.dto.CertResponse;
import com.github.shkim.base.common.exception.DataNotFoundException;
import com.github.shkim.base.common.exception.ResponseCode;
import com.github.shkim.base.common.util.MessageUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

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

    // 결제 세션 만료 시간 (5분)
    private static final Duration SESSION_TTL = Duration.ofMinutes(5);
    private static final String SESSION_KEY_PREFIX = "payment:session:";

    /**
     * 1. 결제 세션 생성
     * 가맹점으로부터 넘어온 결제 파라미터를 Redis에 임시 저장하고,
     * 고유한 세션 ID(결제창 진입을 위한 토큰)를 발급합니다.
     */
    public CertResponse createPaymentSession(CertRequests.CreateSessionReq request) {
        String sessionId = UUID.randomUUID().toString().replace("-", "");
        String redisKey = SESSION_KEY_PREFIX + sessionId;

        try {
            // 요청 파라미터를 JSON으로 직렬화하여 Redis에 저장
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
                .data(sessionId) // 클라이언트에게 세션 ID만 반환 (이 ID로 결제창 URL을 조립하여 팝업을 띄움)
                .build();
    }

    /**
     * 2. 결제 세션 조회 (UI 화면 렌더링 용도)
     * 결제창 진입 시 URL에 포함된 세션 ID를 통해 Redis에 저장된 데이터를 복원합니다.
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
}