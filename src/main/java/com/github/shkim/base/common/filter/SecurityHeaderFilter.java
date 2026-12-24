package com.github.shkim.base.common.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * H2 콘솔을 제외한 HTTP 응답의 MIME, HSTS 및 CSP 보안 헤더 설정.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE) // 가장 먼저 실행
public class SecurityHeaderFilter implements Filter {

    /** 결제창 외부 리소스 범위를 고려한 응답 보안 헤더 구성. */
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;

        // H2 콘솔의 자체 프레임과 스크립트 사용을 위한 보안 헤더 적용 제외
        if (httpRequest.getRequestURI().startsWith("/h2-console")) {
            chain.doFilter(request, response);
            return;
        }

        HttpServletResponse httpResponse = (HttpServletResponse) response;
        // 브라우저가 MIME 타입을 임의로 추측하는 것을 방지
        httpResponse.setHeader("X-Content-Type-Options", "nosniff");
        
        // SecurityConfig에서 X-Frame-Options를 SAMEORIGIN으로 설정

        // 브라우저 내장 XSS 필터 강제 활성화
        httpResponse.setHeader("X-XSS-Protection", "1; mode=block");
        
        // HTTPS 통신 강제 (1년 유지)
        httpResponse.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
        
        // 결제창에서 사용하는 CDN과 인라인 리소스 범위만 CSP 허용
        String cspPolicy = "default-src 'self'; " +
                           "script-src 'self' 'unsafe-inline' https://cdn.tailwindcss.com; " +
                           "style-src 'self' 'unsafe-inline' https://cdnjs.cloudflare.com https://fonts.googleapis.com; " +
                           "font-src 'self' https://cdnjs.cloudflare.com https://fonts.gstatic.com; " +
                           "img-src 'self' data:;";
        httpResponse.setHeader("Content-Security-Policy", cspPolicy);

        chain.doFilter(request, response);
    }
}
