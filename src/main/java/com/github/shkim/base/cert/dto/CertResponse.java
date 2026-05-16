package com.github.shkim.base.cert.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

/**
 * 결제 인증(Cert) 도메인 API 응답 DTO.
 */
@Builder
@Schema(description = "결제 인증 공통 응답 DTO")
public record CertResponse(
        @Schema(description = "결과 상태 코드", example = "0000")
        String resCd, 
        
        @Schema(description = "결과 상세 메시지", example = "정상 처리되었습니다.")
        String resMsg, 
        
        @Schema(description = "실제 비즈니스 응답 데이터 (결제창 URL 또는 세션 ID 등)")
        Object data
) {}