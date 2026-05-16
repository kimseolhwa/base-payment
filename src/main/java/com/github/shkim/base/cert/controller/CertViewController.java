package com.github.shkim.base.cert.controller;

import com.github.shkim.base.cert.dto.CertRequests;
import com.github.shkim.base.cert.service.CertService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 사용자(End-User)가 직접 브라우저로 접근하는 결제창 렌더링 컨트롤러.
 * <p>
 * Thymeleaf를 사용하여 화면을 렌더링하며, 이곳에서 발생한 에러는
 * GlobalViewExceptionHandler를 통해 별도의 공통 에러 HTML로 포워딩됩니다.
 * </p>
 */
@Slf4j
@Controller
@RequestMapping("/cert")
@RequiredArgsConstructor
public class CertViewController {

    private final CertService certService;

    /**
     * 사용자가 결제창 팝업을 띄우는 URL
     * GET /cert/payment?sessionId=xxxx
     */
    @GetMapping("/payment")
    public String showPaymentPage(@RequestParam(name = "sessionId") String sessionId, Model model) {
        log.info("[Cert View] 결제창 진입 - sessionId: {}", sessionId);

        // Redis에서 세션 정보 조회 (없으면 DataNotFoundException 발생 -> 400 에러페이지 렌더링)
        CertRequests.CreateSessionReq sessionData = certService.getPaymentSession(sessionId);

        // 조회한 결제 정보를 화면(Thymeleaf Model)에 전달
        model.addAttribute("sessionData", sessionData);
        model.addAttribute("sessionId", sessionId);

        // src/main/resources/templates/cert/payment_form.html 파일을 렌더링
        return "cert/payment_form";
    }
}