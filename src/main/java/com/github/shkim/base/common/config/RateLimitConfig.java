package com.github.shkim.base.common.config;

import com.github.shkim.base.common.interceptor.RateLimitInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 결제 관련 API의 처리율 제한 인터셉터 등록.
 */
@Configuration
@RequiredArgsConstructor
public class RateLimitConfig implements WebMvcConfigurer {

    private final RateLimitInterceptor rateLimitInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 통지와 결제 조회 API에 처리율 제한 적용
        registry.addInterceptor(rateLimitInterceptor)
                .addPathPatterns("/api/v1/noti/**", "/api/v1/inquiry/**");
    }
}
