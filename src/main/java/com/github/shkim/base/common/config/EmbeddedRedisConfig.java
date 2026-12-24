package com.github.shkim.base.common.config;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import redis.embedded.RedisServer;

import java.io.IOException;

/**
 * local 프로파일의 결제 세션과 멱등성 테스트용 Embedded Redis 관리.
 */
@Slf4j
@Profile("local")
@Configuration
public class EmbeddedRedisConfig {

    @Value("${spring.data.redis.port:6379}")
    private int redisPort;

    private RedisServer redisServer;

    /** 애플리케이션 초기화 시 설정된 포트의 Embedded Redis 시작. */
    @PostConstruct
    public void startRedis() throws IOException {
        redisServer = new RedisServer(redisPort);
        try {
            redisServer.start();
            log.info("[Embedded Redis] 로컬 내장 레디스 서버가 {} 포트로 시작되었습니다.", redisPort);
        } catch (Exception e) {
            log.warn("[Embedded Redis] 기동 실패 (이미 레디스가 실행 중일 수 있습니다): {}", e.getMessage());
        }
    }

    /** 애플리케이션 종료 시 직접 시작한 Embedded Redis 정리. */
    @PreDestroy
    public void stopRedis() {
        if (redisServer != null) {
            try {
                redisServer.stop();
                log.info("[Embedded Redis] 로컬 내장 레디스 서버가 성공적으로 종료되었습니다.");
            } catch (Exception e) {
                // 종료 정리 실패가 애플리케이션 셧다운을 막지 않도록 로그만 기록
                log.error("[Embedded Redis] 레디스 서버 종료 중 오류 발생: {}", e.getMessage());
            }
        }
    }
}
