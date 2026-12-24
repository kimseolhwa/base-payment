package com.github.shkim.base.noti.service;

import com.github.shkim.base.common.exception.ResponseCode;
import com.github.shkim.base.common.util.MessageUtils;
import com.github.shkim.base.noti.dto.NotiRequests;
import com.github.shkim.base.noti.dto.NotiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 결제 처리에서 통지 Outbox 저장을 요청하는 진입점. */
@Service
@RequiredArgsConstructor
public class NotiService {

    private final NotiOutboxService notiOutboxService;
    private final MessageUtils messageUtils;

    /**
     * 결제 트랜잭션과 함께 통지 Outbox 저장.
     * 외부 HTTP 호출은 트랜잭션 커밋 후 별도 전달 컴포넌트에서 수행.
     */
    public NotiResponse processAndSendNoti(NotiRequests.SendReq request) {
        long outboxId = notiOutboxService.enqueue(request);

        return NotiResponse.builder()
                .resCd(ResponseCode.SUCCESS.getCode())
                .resMsg(messageUtils.getMessage(ResponseCode.SUCCESS.getMessageKey())
                        + " (통지 대기 ID: " + outboxId + ")")
                .build();
    }
}
