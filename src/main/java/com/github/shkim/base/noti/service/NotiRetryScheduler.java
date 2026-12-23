package com.github.shkim.base.noti.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.Executor;

@Component
public class NotiRetryScheduler {

    private final NotiOutboxService notiOutboxService;
    private final NotiDeliveryService notiDeliveryService;

    private final Executor notificationExecutor;

    public NotiRetryScheduler(NotiOutboxService notiOutboxService,
                              NotiDeliveryService notiDeliveryService,
                              @Qualifier("notificationExecutor") Executor notificationExecutor) {
        this.notiOutboxService = notiOutboxService;
        this.notiDeliveryService = notiDeliveryService;
        this.notificationExecutor = notificationExecutor;
    }

    @Scheduled(
            fixedDelayString = "${app.notification.retry-fixed-delay:30000}",
            initialDelayString = "${app.notification.retry-initial-delay:60000}"
    )
    public void retryFailedNotifications() {
        notiOutboxService.findRetryableIds()
                .forEach(outboxId -> notificationExecutor.execute(() -> notiDeliveryService.deliver(outboxId)));
    }
}
