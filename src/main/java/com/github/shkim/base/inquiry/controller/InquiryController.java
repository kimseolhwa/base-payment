package com.github.shkim.base.inquiry.controller;

import com.github.shkim.base.common.security.MerchantAuthorizationService;
import com.github.shkim.base.inquiry.service.InquiryService;
import com.github.shkim.base.inquiry.dto.InquiryRequests;
import com.github.shkim.base.inquiry.dto.InquiryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 인증된 가맹점의 결제 내역 조회 요청 검증 및 서비스 위임.
 */
@Tag(name = "Inquiry API", description = "결제 데이터 조회 관련 API")
@Slf4j
@RestController
@RequestMapping("/api/v1/inquiry")
@RequiredArgsConstructor
public class InquiryController {

    private final InquiryService inquiryService;
    private final MerchantAuthorizationService merchantAuthorizationService;

    /** 요청 가맹점 소유권 확인 후 주문 ID에 해당하는 결제 내역 반환. */
    @Operation(summary = "결제 상세 내역 조회", description = "가맹점 ID와 주문 ID를 기반으로 결제 상세 내역을 조회합니다.")
    @PostMapping("/payment")
    public ResponseEntity<InquiryResponse> getPaymentDetail(@Valid @RequestBody InquiryRequests.PaymentDetailReq request) {
        merchantAuthorizationService.verifyMerchant(request.merchantId());
        log.info("[Inquiry] 결제 내역 조회 요청: merchantId={}, orderId={}", request.merchantId(), request.orderId());

        InquiryResponse response = inquiryService.getPaymentDetail(request);
        return ResponseEntity.ok(response);
    }
}
