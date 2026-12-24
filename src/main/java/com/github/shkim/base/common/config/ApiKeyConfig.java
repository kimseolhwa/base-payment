package com.github.shkim.base.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ApiKeyConfig {

    /**
     * 테스트에서 키 만료와 유예기간 계산을 고정하기 위한 시간 빈 분리.
     */
    @Bean
    public Clock apiKeyClock() {
        return Clock.systemDefaultZone();
    }
}
