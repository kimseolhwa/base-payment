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
 * 결제 세션 조회 및 Thymeleaf 결제창 렌더링.
 */
@Slf4j
@Controller
@RequestMapping("/cert")
@RequiredArgsConstructor
public class CertViewController {

    private final CertService certService;

    @GetMapping("/payment")
    public String showPaymentPage(@RequestParam(name = "sessionId") String sessionId, Model model) {
        log.info("[Cert View] 결제창 진입");

        CertRequests.CreateSessionReq sessionData = certService.getPaymentSession(sessionId);

        model.addAttribute("sessionData", sessionData);
        model.addAttribute("sessionId", sessionId);

        return "cert/payment_form";
    }
}
