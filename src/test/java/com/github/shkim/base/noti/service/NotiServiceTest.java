package com.github.shkim.base.noti.service;

import com.github.shkim.base.common.exception.ResponseCode;
import com.github.shkim.base.common.util.MessageUtils;
import com.github.shkim.base.noti.dto.NotiRequests;
import com.github.shkim.base.noti.dto.NotiResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class NotiServiceTest {

    @Mock
    private NotiOutboxService notiOutboxService;

    @Mock
    private MessageUtils messageUtils; // MessageUtils Mock 추가

    @InjectMocks
    private NotiService notiService; // 테스트 대상

    @Test
    @DisplayName("통지 요청을 Outbox에 저장하고 대기 ID를 반환한다")
    void processAndSendNoti_Success() {
        // given
        NotiRequests.SendReq req = new NotiRequests.SendReq("TEST_M001", "ORD001", new BigDecimal("1000"), "SUCCESS");

        given(notiOutboxService.enqueue(req)).willReturn(42L);
        given(messageUtils.getMessage(eq(ResponseCode.SUCCESS.getMessageKey()))).willReturn("Processed successfully.");

        // when
        NotiResponse response = notiService.processAndSendNoti(req);

        // then
        assertThat(response.resCd()).isEqualTo(ResponseCode.SUCCESS.getCode());
        assertThat(response.resMsg()).isEqualTo("Processed successfully. (통지 대기 ID: 42)");

        verify(notiOutboxService).enqueue(req);
    }
}
