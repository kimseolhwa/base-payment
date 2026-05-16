package com.github.shkim.base.cert.controller;

import com.github.shkim.base.cert.dto.CertRequests;
import com.github.shkim.base.cert.dto.CertResponse;
import com.github.shkim.base.cert.service.CertService;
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
 * 결제창 팝업을 띄우기 위해 가맹점 서버가 백엔드로 최초 세션 생성을 요청하는 API 컨트롤러
 */
@Tag(name = "Cert API", description = "결제 인증 세션 발급 API")
@Slf4j
@RestController
@RequestMapping("/api/v1/cert")
@RequiredArgsConstructor
public class CertApiController {

    private final CertService certService;

    @Operation(summary = "결제 세션 생성", description = "가맹점이 결제 파라미터를 넘겨 5분간 유효한 세션 ID를 발급받습니다.")
    @PostMapping("/session")
    public ResponseEntity<CertResponse> createSession(@Valid @RequestBody CertRequests.CreateSessionReq request) {
        log.info("[Cert API] 세션 생성 요청: merchantId={}, orderId={}", request.merchantId(), request.orderId());

        CertResponse response = certService.createPaymentSession(request);
        return ResponseEntity.ok(response);
    }
}