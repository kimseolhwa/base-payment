package com.github.shkim.base.noti.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.Executor;

/** 실패했거나 전달되지 않은 Outbox 조회 및 Spring 관리 Executor에 재전달 작업 등록. */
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

    /** 한 번의 스케줄 실행에서 설정된 배치 크기만큼 재시도 대상 전달. */
    @Scheduled(
            fixedDelayString = "${app.notification.retry-fixed-delay:30000}",
            initialDelayString = "${app.notification.retry-initial-delay:60000}"
    )
    public void retryFailedNotifications() {
        notiOutboxService.findRetryableIds()
                .forEach(outboxId -> notificationExecutor.execute(() -> notiDeliveryService.deliver(outboxId)));
    }
}
