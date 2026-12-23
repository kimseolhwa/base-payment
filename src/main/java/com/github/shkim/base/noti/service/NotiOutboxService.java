package com.github.shkim.base.noti.service;

import com.github.shkim.base.noti.domain.NotiOutbox;
import com.github.shkim.base.noti.dto.NotiRequests;
import com.github.shkim.base.noti.event.NotiQueuedEvent;
import com.github.shkim.base.noti.mapper.NotiMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class NotiOutboxService {

    private final NotiMapper notiMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${app.notification.max-attempts:5}")
    private int maxAttempts;

    @Value("${app.notification.batch-size:50}")
    private int batchSize;

    @Value("${app.notification.delivery-lease-seconds:30}")
    private long deliveryLeaseSeconds;

    @Transactional
    public long enqueue(NotiRequests.SendReq request) {
        NotiOutbox outbox = NotiOutbox.pending(request);
        if (notiMapper.insertNotiHistory(outbox) != 1 || outbox.getSeq() == null) {
            throw new IllegalStateException("통지 Outbox 저장에 실패했습니다.");
        }
        eventPublisher.publishEvent(new NotiQueuedEvent(outbox.getSeq()));
        return outbox.getSeq();
    }

    @Transactional
    public boolean claim(long outboxId) {
        LocalDateTime leaseUntil = LocalDateTime.now().plusSeconds(deliveryLeaseSeconds);
        return notiMapper.claimForDelivery(outboxId, maxAttempts, leaseUntil) == 1;
    }

    @Transactional(readOnly = true)
    public Optional<NotiOutbox> findById(long outboxId) {
        return Optional.ofNullable(notiMapper.findById(outboxId));
    }

    @Transactional(readOnly = true)
    public List<Long> findRetryableIds() {
        return notiMapper.findRetryableIds(maxAttempts, batchSize);
    }

    @Transactional
    public void markSuccess(long outboxId) {
        if (notiMapper.markSuccess(outboxId) != 1) {
            throw new IllegalStateException("통지 성공 상태 저장에 실패했습니다.");
        }
    }

    @Transactional
    public void markFailed(long outboxId, String lastError, LocalDateTime nextAttemptAt) {
        if (notiMapper.markFailed(outboxId, lastError, nextAttemptAt) != 1) {
            throw new IllegalStateException("통지 실패 상태 저장에 실패했습니다.");
        }
    }
}
