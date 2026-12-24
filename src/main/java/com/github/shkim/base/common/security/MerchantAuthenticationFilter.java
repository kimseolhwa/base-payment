package com.github.shkim.base.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 가맹점 API의 Bearer 키 검증 및 인증된 merchantId의 SecurityContext 저장.
 * 결제 세션으로 검증하는 브라우저 승인 API의 필터 대상 제외.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MerchantAuthenticationFilter extends OncePerRequestFilter {

    private final ObjectMapper objectMapper;
    private final MerchantCredentialService merchantCredentialService;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        String requestURI = request.getRequestURI();

        // 브라우저 결제 승인의 서버 발급 결제 세션 기반 검증
        if (!requestURI.startsWith("/api/")
            || requestURI.startsWith("/api/v1/cert/approve")
            || requestURI.contains("/swagger-ui")
            || requestURI.contains("/v3/api-docs")) {
            filterChain.doFilter(request, response);
            return;
        }

        String authHeader = request.getHeader("Authorization");
        if (!StringUtils.hasText(authHeader) || !authHeader.startsWith("Bearer ")) {
            log.warn("[Authentication] 인증 헤더 누락 또는 형식 오류. URI: {}", requestURI);
            sendErrorResponse(response, HttpStatus.UNAUTHORIZED, "인증 정보가 누락되었습니다. (Authorization: Bearer {secretKey})");
            return;
        }

        String token = authHeader.substring(7);
        String merchantId = merchantCredentialService.authenticate(token).orElse(null);
        if (!StringUtils.hasText(merchantId)) {
            log.warn("[Authentication] 유효하지 않은 API 키 접근. URI: {}", requestURI);
            sendErrorResponse(response, HttpStatus.FORBIDDEN, "유효하지 않은 가맹점 인증 키입니다.");
            return;
        }

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(merchantId, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(authentication);

        try {
            filterChain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    /** 인증 실패 요청의 필터 체인 중단 및 공통 JSON 오류 응답. */
    private void sendErrorResponse(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        Map<String, Object> errorBody = new HashMap<>();
        errorBody.put("res_cd", "4010");
        errorBody.put("res_msg", message);

        response.getWriter().write(objectMapper.writeValueAsString(errorBody));
    }
}
