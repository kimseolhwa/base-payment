package com.github.shkim.base.noti.event;

import com.github.shkim.base.noti.service.NotiDeliveryService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class NotiQueuedEventListener {

    private final NotiDeliveryService notiDeliveryService;

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onQueued(NotiQueuedEvent event) {
        notiDeliveryService.deliver(event.outboxId());
    }
}
