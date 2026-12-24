package com.github.shkim.base.inquiry.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** 결제 조회 API 요청 DTO 정의. */
public class InquiryRequests {

    /**
     * 가맹점 ID와 주문 ID로 결제 상세 내역을 조회하는 요청
     *
     * @param merchantId 가맹점 식별 ID
     * @param orderId 주문 식별 ID
     */
    @Schema(description = "결제 상세 내역 조회 요청 DTO")
    public record PaymentDetailReq(
            @Schema(description = "가맹점 식별 ID", example = "TEST_M001")
            @NotBlank(message = "가맹점 ID(merchantId)는 필수입니다.") String merchantId,
            
            @Schema(description = "주문 식별 ID", example = "ORD202603230001")
            @NotBlank(message = "주문 ID(orderId)는 필수입니다.") String orderId
    ) {}

    /**
     * 가맹점 ID로 상점 정보를 조회하는 요청
     */
    @Schema(description = "상점 정보 조회 요청 DTO")
    public record MerchantInfoReq(
            @Schema(description = "가맹점 식별 ID", example = "TEST_M001")
            @NotBlank(message = "가맹점 ID(merchantId)는 필수입니다.") String merchantId
    ) {}
}
