package com.github.shkim.base.noti.service;

import com.github.shkim.base.noti.domain.NotiOutbox;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotiDeliveryService {

    private static final int MAX_ERROR_LENGTH = 1000;

    private final NotiOutboxService notiOutboxService;
    private final ExternalNotiClient externalNotiClient;

    public void deliver(long outboxId) {
        if (!notiOutboxService.claim(outboxId)) {
            return;
        }

        NotiOutbox outbox = notiOutboxService.findById(outboxId)
                .orElseThrow(() -> new IllegalStateException("통지 Outbox를 찾을 수 없습니다: " + outboxId));

        try {
            externalNotiClient.callExternalApi(outbox.toRequest());
            notiOutboxService.markSuccess(outboxId);
        } catch (Exception e) {
            int nextFailureCount = outbox.getFailureCount() + 1;
            LocalDateTime nextAttemptAt = LocalDateTime.now().plusSeconds(retryDelaySeconds(nextFailureCount));
            notiOutboxService.markFailed(outboxId, errorMessage(e), nextAttemptAt);
            log.warn("[Noti] 통지 전달 실패 - outboxId: {}, failureCount: {}", outboxId, nextFailureCount);
        }
    }

    private long retryDelaySeconds(int failureCount) {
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
