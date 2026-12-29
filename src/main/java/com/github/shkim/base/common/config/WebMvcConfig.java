package com.github.shkim.base.common.config;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.boot.http.converter.autoconfigure.ServerHttpMessageConvertersCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * API CORS 허용 목록과 JSON 응답의 HTML 문자 이스케이프 정책 구성.
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Value("${cors.allowed-origins:}")
    private String[] allowedOrigins;

    /** 설정에 명시한 Origin의 API 교차 출처 요청만 허용. */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        // 허용 출처 미설정 시 CORS 매핑을 등록하지 않고 기본 거부 상태 유지
        if (allowedOrigins.length == 0 || (allowedOrigins.length == 1 && !StringUtils.hasText(allowedOrigins[0]))) {
            return;
        }
        registry.addMapping("/api/**") // 결제창 정적 리소스는 CORS 대상에서 제외
                .allowedOrigins(allowedOrigins) // 자격 증명 허용에 따른 와일드카드 사용 제외
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600); // Preflight 결과의 1시간 캐시
    }

    /** JSON 응답 직렬화 시 HTML 의미 문자의 엔티티 이스케이프 변환. */
    @Bean
    public ServerHttpMessageConvertersCustomizer jsonEscapeConverter(JsonMapper jsonMapper) {
        JacksonJsonHttpMessageConverter converter = new JacksonJsonHttpMessageConverter(jsonMapper) {
            @Override
            protected ObjectWriter customizeWriter(ObjectWriter writer, JavaType javaType, MediaType mediaType) {
                // 요청 역직렬화 설정은 유지하고 응답 작성 시에만 HTML 이스케이프 정책 적용
                return super.customizeWriter(writer, javaType, mediaType).with(new HtmlCharacterEscapes());
            }
        };
        return builder -> builder.withJsonConverter(converter);
    }
}
