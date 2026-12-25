package com.github.shkim.base.common.config;

import com.github.shkim.base.common.security.MerchantAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/** API 인증 필터 실행 순서와 브라우저 보안 정책 구성. */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final MerchantAuthenticationFilter merchantAuthenticationFilter;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            // 인증 필터보다 먼저 CORS 사전 요청을 처리하도록 Security 필터 체인과 MVC 정책 연계
            .cors(Customizer.withDefaults())
            // 서버 세션에 상태를 보관하지 않는 API와 로컬 H2 콘솔의 CSRF 검사 제외
            .csrf(csrf -> csrf
                .ignoringRequestMatchers("/api/**", "/h2-console/**")
            )
            .sessionManagement(session -> session
                .sessionFixation().changeSessionId()
            )
            .headers(headers -> headers
                // 로컬 H2 콘솔의 동일 출처 iframe 동작 허용
                .frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin)
            )
            .authorizeHttpRequests(auth -> auth
                // MerchantAuthenticationFilter의 경로별 가맹점 API 인증 처리
                .anyRequest().permitAll()
            )
            // 기본 폼 로그인 필터보다 앞선 API 키 검증
            .addFilterBefore(merchantAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
