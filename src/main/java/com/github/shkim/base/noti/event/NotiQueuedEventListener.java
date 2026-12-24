package com.github.shkim.base.noti.event;

import com.github.shkim.base.noti.service.NotiDeliveryService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 결제 트랜잭션 커밋 이후 새 Outbox의 비동기 전달 시작. */
@Component
@RequiredArgsConstructor
public class NotiQueuedEventListener {

    private final NotiDeliveryService notiDeliveryService;

    /** 롤백된 결제의 통지 발송 방지를 위한 AFTER_COMMIT 단계 처리. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onQueued(NotiQueuedEvent event) {
        notiDeliveryService.deliver(event.outboxId());
    }
}
