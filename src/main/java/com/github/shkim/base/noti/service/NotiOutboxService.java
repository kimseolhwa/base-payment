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
import java.util.UUID;

/**
 * 통지 Outbox 저장, 전달 선점 및 상태 변경의 짧은 DB 트랜잭션 처리.
 * lease_token 조건을 통한 현재 선점 작업자만의 결과 반영.
 */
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

    /** 결제 트랜잭션의 Outbox 저장 및 커밋 이후 전달 이벤트 발행. */
    @Transactional
    public long enqueue(NotiRequests.SendReq request) {
        NotiOutbox outbox = NotiOutbox.pending(request);
        if (notiMapper.insertNotiHistory(outbox) != 1 || outbox.getSeq() == null) {
            throw new IllegalStateException("통지 Outbox 저장에 실패했습니다.");
        }
        eventPublisher.publishEvent(new NotiQueuedEvent(outbox.getSeq()));
        return outbox.getSeq();
    }

    /** 전달 가능한 Outbox의 새 lease_token과 만료 시각 설정을 통한 선점. */
    @Transactional
    public Optional<String> claim(long outboxId) {
        String leaseToken = UUID.randomUUID().toString();
        LocalDateTime leaseUntil = LocalDateTime.now().plusSeconds(deliveryLeaseSeconds);
        if (notiMapper.claimForDelivery(outboxId, maxAttempts, leaseUntil, leaseToken) != 1) {
            return Optional.empty();
        }
        return Optional.of(leaseToken);
    }

    /** 선점 시 발급한 토큰이 일치하는 Outbox 조회. */
    @Transactional(readOnly = true)
    public Optional<NotiOutbox> findClaimedById(long outboxId, String leaseToken) {
        return Optional.ofNullable(notiMapper.findClaimedById(outboxId, leaseToken));
    }

    /** 재시도 시각이 경과하고 최대 실패 횟수에 도달하지 않은 Outbox ID 조회. */
    @Transactional(readOnly = true)
    public List<Long> findRetryableIds() {
        return notiMapper.findRetryableIds(maxAttempts, batchSize);
    }

    /** 현재 lease_token 일치 시 전달 성공 상태 반영. */
    @Transactional
    public boolean markSuccess(long outboxId, String leaseToken) {
        return notiMapper.markSuccess(outboxId, leaseToken) == 1;
    }

    /** 현재 lease_token 일치 시 실패 정보와 다음 재시도 시각 반영. */
    @Transactional
    public boolean markFailed(long outboxId, String leaseToken, String lastError, LocalDateTime nextAttemptAt) {
        return notiMapper.markFailed(outboxId, leaseToken, lastError, nextAttemptAt) == 1;
    }
}
