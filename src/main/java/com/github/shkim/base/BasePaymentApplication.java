package com.github.shkim.base;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Base Payment 애플리케이션 시작점.
 * 비동기 통지, 재시도 스케줄러 및 설정 프로퍼티 스캔 활성화.
 */
@EnableAsync
@EnableScheduling
@ConfigurationPropertiesScan
@SpringBootApplication
public class BasePaymentApplication {

    /**
     * Spring Boot 컨텍스트와 내장 웹 서버 시작.
     *
     * @param args 실행 시 전달받는 커맨드라인 인수
     */
    public static void main(String[] args) {
        SpringApplication.run(BasePaymentApplication.class, args);
    }
}
