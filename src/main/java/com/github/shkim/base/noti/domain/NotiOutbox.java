package com.github.shkim.base.noti.domain;

import com.github.shkim.base.noti.dto.NotiRequests;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
public class NotiOutbox {

    private Long seq;
    private String merchantId;
    private String orderId;
    private BigDecimal amount;
    private String paymentStatus;
    private String deliveryStatus;
    private int failureCount;
    private String lastError;
    private LocalDateTime nextAttemptAt;
    private String leaseToken;
    private LocalDateTime sentAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static NotiOutbox pending(NotiRequests.SendReq request) {
        NotiOutbox outbox = new NotiOutbox();
        outbox.merchantId = request.merchantId();
        outbox.orderId = request.orderId();
        outbox.amount = request.amount();
        outbox.paymentStatus = request.status();
        return outbox;
    }

    public NotiRequests.SendReq toRequest() {
        return new NotiRequests.SendReq(merchantId, orderId, amount, paymentStatus);
    }
}
