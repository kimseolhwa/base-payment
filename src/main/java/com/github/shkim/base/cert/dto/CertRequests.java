package com.github.shkim.base.cert.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

/**
 * 결제 인증(Cert) 도메인 API 요청 DTO 모음.
 */
public class CertRequests {

    /**
     * 프론트엔드/외부 가맹점에서 결제창(UI)을 띄우기 위해 최초 인증 세션을 요청하는 DTO
     */
    @Schema(description = "결제 세션 생성 요청 DTO")
    public record CreateSessionReq(
            @Schema(description = "가맹점 식별 ID", example = "TEST_M001")
            @NotBlank(message = "가맹점 ID는 필수입니다.") String merchantId,
            
            @Schema(description = "주문 식별 ID", example = "ORD202603230001")
            @NotBlank(message = "주문 ID는 필수입니다.") String orderId,
            
            @Schema(description = "결제 금액", type = "number", example = "50000")
            @NotNull(message = "결제 금액은 필수입니다.")
            @DecimalMin(value = "1", message = "결제 금액은 1 이상이어야 합니다.") BigDecimal amount,
            
            @Schema(description = "주문 상품명", example = "나이키 운동화 외 1건")
            @NotBlank(message = "상품명은 필수입니다.") String productName,
            
            @Schema(description = "결제 성공/실패 시 돌아갈 가맹점 URL", example = "http://localhost:3000/callback")
            @NotBlank(message = "Return URL은 필수입니다.")
            @Pattern(regexp = "^https?://.+", message = "Return URL은 http 또는 https URL이어야 합니다.") String returnUrl
    ) {}
    
    /**
     * 사용자가 렌더링된 화면에서 카드 정보를 입력하고 '결제 승인'을 누를 때 폼으로 전송되는 DTO
     */
    public record ApprovePaymentReq(
            @NotBlank(message = "세션 ID는 필수입니다.") String sessionId,
            @NotBlank(message = "카드 번호는 필수입니다.")
            @Pattern(regexp = "^(?:\\d{4}-?){3}\\d{4}$", message = "카드 번호 형식이 올바르지 않습니다.") String cardNo,
            @NotBlank(message = "카드 유효기간은 필수입니다.")
            @Pattern(regexp = "^(0[1-9]|1[0-2])\\d{2}$", message = "카드 유효기간은 MMYY 형식이어야 합니다.") String expiry,
            @NotBlank(message = "비밀번호 앞 2자리는 필수입니다.")
            @Pattern(regexp = "^\\d{2}$", message = "비밀번호 앞 2자리는 숫자여야 합니다.") String pwd2Digit
    ) {}
}
