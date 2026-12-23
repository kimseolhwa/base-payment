package com.github.shkim.base.noti.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.Executor;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class NotiRetrySchedulerTest {

    @Test
    @DisplayName("재시도 대상은 Spring 관리 Executor에 전달한다")
    void dispatchesRetryableNotifications() {
        NotiOutboxService outboxService = mock(NotiOutboxService.class);
        NotiDeliveryService deliveryService = mock(NotiDeliveryService.class);
        Executor directExecutor = Runnable::run;
        NotiRetryScheduler scheduler = new NotiRetryScheduler(outboxService, deliveryService, directExecutor);
        given(outboxService.findRetryableIds()).willReturn(List.of(10L, 20L));

        scheduler.retryFailedNotifications();

        verify(deliveryService).deliver(10L);
        verify(deliveryService).deliver(20L);
    }
}
