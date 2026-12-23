package com.github.shkim.base.cert.controller;

import com.github.shkim.base.cert.dto.CertRequests;
import com.github.shkim.base.cert.dto.CertResponse;
import com.github.shkim.base.cert.service.CertService;
import com.github.shkim.base.common.annotation.Idempotent;
import com.github.shkim.base.common.security.MerchantAuthorizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 결제 세션 생성 및 최종 승인을 처리하는 API 컨트롤러
 */
@Tag(name = "Cert API", description = "결제 인증 및 승인 관련 API")
@Slf4j
@RestController
@RequestMapping("/api/v1/cert")
@RequiredArgsConstructor
public class CertApiController {

    private final CertService certService;
    private final MerchantAuthorizationService merchantAuthorizationService;

    @Operation(summary = "결제 세션 생성", description = "가맹점이 결제 파라미터를 넘겨 5분간 유효한 세션 ID를 발급받습니다.")
    @PostMapping("/session")
    public ResponseEntity<CertResponse> createSession(@Valid @RequestBody CertRequests.CreateSessionReq request) {
        merchantAuthorizationService.verifyMerchant(request.merchantId());
        log.info("[Cert API] 세션 생성 요청: merchantId={}, orderId={}", request.merchantId(), request.orderId());

        CertResponse response = certService.createPaymentSession(request);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "결제 승인", description = "결제창에서 수집된 카드 정보를 바탕으로 최종 결제 승인을 수행합니다.")
    @PostMapping(value = "/approve", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    @Idempotent // 중복 결제(따닥) 방지를 위한 멱등성 보장 AOP
    public ResponseEntity<CertResponse> approvePayment(
            @Valid @ModelAttribute CertRequests.ApprovePaymentReq request,
            @RequestParam(name = "Idempotency-Key") String idempotencyKey) {
        log.info("[Cert API] 결제 승인 요청: sessionId={}", request.sessionId());

        CertResponse response = certService.approvePayment(request, idempotencyKey);
        return ResponseEntity.ok(response);
    }
}
