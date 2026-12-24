package com.github.shkim.base.inquiry.service;

import com.github.shkim.base.common.exception.DataNotFoundException;
import com.github.shkim.base.common.exception.ResponseCode;
import com.github.shkim.base.common.crypto.CryptoService;
import com.github.shkim.base.common.util.MessageUtils;
import com.github.shkim.base.inquiry.dto.InquiryRequests;
import com.github.shkim.base.inquiry.dto.InquiryResponse;
import com.github.shkim.base.inquiry.mapper.InquiryMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.Map;

/**
 * 가맹점 결제 원장 조회 및 응답용 카드번호 마스킹.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InquiryService {

    private final InquiryMapper inquiryMapper;
    private final MessageUtils messageUtils;
    private final CryptoService cryptoService;

    /** 결제 원장 직접 조회 및 암호화된 카드번호의 복호화 후 응답용 마스킹. */
    @Transactional(readOnly = true)
    public InquiryResponse getPaymentDetail(InquiryRequests.PaymentDetailReq request) {
        log.info("[Inquiry Service] DB 실제 조회 실행 - orderId: {}", request.orderId());

        Map<String, Object> resultData = inquiryMapper.selectPaymentDetail(request);

        if (CollectionUtils.isEmpty(resultData)) {
            throw new DataNotFoundException("해당 주문 ID(" + request.orderId() + ")의 결제 내역이 존재하지 않습니다.");
        }

        String cardNumberKey = resultData.keySet().stream()
                .filter(key -> "card_no".equalsIgnoreCase(key))
                .findFirst()
                .orElse(null);
        if (cardNumberKey != null && resultData.get(cardNumberKey) != null) {
            // 복호화한 카드번호 원문의 서비스 외부 전달 방지
            String encryptedCardNo = String.valueOf(resultData.get(cardNumberKey));
            String decryptedCardNo = cryptoService.decrypt("payment", encryptedCardNo);
            resultData.put(cardNumberKey, maskCardNumber(decryptedCardNo));
        }

        return InquiryResponse.builder()
                .resCd(ResponseCode.SUCCESS.getCode())
                .resMsg(messageUtils.getMessage(ResponseCode.SUCCESS.getMessageKey()))
                .data(resultData)
                .build();
    }

    private String maskCardNumber(String cardNumber) {
        String digits = cardNumber.replaceAll("[^0-9]", "");
        if (digits.length() < 8) {
            return "*".repeat(digits.length());
        }
        return digits.substring(0, 4)
                + "*".repeat(digits.length() - 8)
                + digits.substring(digits.length() - 4);
    }
}
