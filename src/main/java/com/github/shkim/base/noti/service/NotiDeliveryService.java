package com.github.shkim.base.noti.service;

import com.github.shkim.base.noti.domain.NotiOutbox;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Outbox 선점 후 외부 통지 호출과 전달 결과·재시도 정보 기록.
 * 외부 HTTP 호출의 DB 트랜잭션 외부 수행.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotiDeliveryService {

    private static final int MAX_ERROR_LENGTH = 1000;

    private final NotiOutboxService notiOutboxService;
    private final ExternalNotiClient externalNotiClient;

    /**
     * Outbox 한 건 전달 및 다른 작업자가 선점한 건의 중복 처리 방지.
     */
    public void deliver(long outboxId) {
        Optional<String> claimedToken = notiOutboxService.claim(outboxId);
        if (claimedToken.isEmpty()) {
            return;
        }
        String leaseToken = claimedToken.get();

        Optional<NotiOutbox> claimedOutbox = notiOutboxService.findClaimedById(outboxId, leaseToken);
        if (claimedOutbox.isEmpty()) {
            log.warn("[Noti] 선점한 Outbox를 조회하지 못했습니다. outboxId={}", outboxId);
            return;
        }
        NotiOutbox outbox = claimedOutbox.get();

        // DB 연결 장기 점유 방지를 위한 선점 트랜잭션 종료 후 외부 호출
        try {
            externalNotiClient.callExternalApi(outbox.toRequest());
        } catch (Exception e) {
            int nextFailureCount = outbox.getFailureCount() + 1;
            LocalDateTime nextAttemptAt = LocalDateTime.now().plusSeconds(retryDelaySeconds(nextFailureCount));
            if (!notiOutboxService.markFailed(outboxId, leaseToken, errorMessage(e), nextAttemptAt)) {
                log.warn("[Noti] lease 만료로 실패 상태를 반영하지 못했습니다. outboxId={}", outboxId);
                return;
            }
            log.warn("[Noti] 통지 전달 실패 - outboxId={}, failureCount={}", outboxId, nextFailureCount);
            return;
        }

        if (!notiOutboxService.markSuccess(outboxId, leaseToken)) {
            // 외부 호출 성공 후 상태 반영 전 lease 만료 시 재시도에 따른 중복 통지 가능
            log.warn("[Noti] lease 만료로 성공 상태를 반영하지 못했습니다. outboxId={}", outboxId);
        }
    }

    private long retryDelaySeconds(int failureCount) {
        // 연속 실패 횟수에 따른 대기 시간 증가 및 최대 5분 제한
        return Math.min(300, 1L << Math.min(failureCount, 8));
    }

    private String errorMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            message = exception.getClass().getSimpleName();
        }
        return message.substring(0, Math.min(message.length(), MAX_ERROR_LENGTH));
    }
}
