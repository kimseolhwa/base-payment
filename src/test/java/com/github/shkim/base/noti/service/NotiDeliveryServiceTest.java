package com.github.shkim.base.noti.service;

import com.github.shkim.base.noti.domain.NotiOutbox;
import com.github.shkim.base.noti.dto.NotiRequests;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class NotiDeliveryServiceTest {

    @Mock
    private NotiOutboxService notiOutboxService;

    @Mock
    private ExternalNotiClient externalNotiClient;

    @InjectMocks
    private NotiDeliveryService notiDeliveryService;

    @Test
    @DisplayName("전달 lease를 획득하지 못하면 중복 호출하지 않는다")
    void skipsWhenClaimFails() {
        given(notiOutboxService.claim(1L)).willReturn(Optional.empty());

        notiDeliveryService.deliver(1L);

        verify(externalNotiClient, never()).callExternalApi(org.mockito.ArgumentMatchers.any());
        verify(notiOutboxService, never()).markSuccess(
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    @DisplayName("외부 통지 성공 시 SUCCESS 상태로 변경한다")
    void marksSuccess() {
        NotiOutbox outbox = outbox(0);
        given(notiOutboxService.claim(1L)).willReturn(Optional.of("lease-1"));
        given(notiOutboxService.findClaimedById(1L, "lease-1")).willReturn(Optional.of(outbox));
        given(externalNotiClient.callExternalApi(org.mockito.ArgumentMatchers.any()))
                .willReturn("OK");

        notiDeliveryService.deliver(1L);

        verify(notiOutboxService).markSuccess(1L, "lease-1");
        verify(notiOutboxService, never()).markFailed(
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("외부 통지 실패 시 오류와 다음 재시도 시각을 기록한다")
    void recordsFailureAndRetryTime() {
        NotiOutbox outbox = outbox(2);
        given(notiOutboxService.claim(1L)).willReturn(Optional.of("lease-1"));
        given(notiOutboxService.findClaimedById(1L, "lease-1")).willReturn(Optional.of(outbox));
        given(externalNotiClient.callExternalApi(org.mockito.ArgumentMatchers.any()))
                .willThrow(new NotificationDeliveryException("연결 실패", new RuntimeException("timeout")));

        LocalDateTime before = LocalDateTime.now();
        notiDeliveryService.deliver(1L);

        ArgumentCaptor<LocalDateTime> retryAt = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(notiOutboxService).markFailed(eq(1L), eq("lease-1"), eq("연결 실패"), retryAt.capture());
        assertThat(retryAt.getValue()).isAfter(before);
        verify(notiOutboxService, never()).markSuccess(1L, "lease-1");
    }

    private NotiOutbox outbox(int failureCount) {
        NotiOutbox outbox = NotiOutbox.pending(new NotiRequests.SendReq(
                "TEST_M001", "ORD001", new BigDecimal("1000"), "SUCCESS"));
        outbox.setSeq(1L);
        outbox.setFailureCount(failureCount);
        return outbox;
    }
}
