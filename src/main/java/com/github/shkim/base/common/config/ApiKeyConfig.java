package com.github.shkim.base.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ApiKeyConfig {

    /**
     * 키 만료와 유예기간 계산을 테스트에서 고정할 수 있도록 시간을 빈으로 분리한다.
     */
    @Bean
    public Clock apiKeyClock() {
        return Clock.systemDefaultZone();
    }
}
