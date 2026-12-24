package com.github.shkim.base.common.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Form·쿼리 파라미터와 헤더 정제용 요청 래퍼의 필터 체인 적용.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class XssFilter implements Filter {

    /** H2 콘솔을 제외한 요청의 XSS 정제 래핑 및 다음 필터 전달. */
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) request;

        // H2 콘솔의 자체 요청 파라미터와 헤더 변경 방지를 위한 제외
        if (httpRequest.getRequestURI().startsWith("/h2-console")) {
            chain.doFilter(request, response);
            return;
        }

        XssRequestWrapper xssWrapper = new XssRequestWrapper(httpRequest);
        chain.doFilter(xssWrapper, response);
    }
}
