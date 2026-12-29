package com.github.shkim.base.common.config;

import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.redis.lettuce.cas.LettuceBasedProxyManager;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;
import org.springframework.boot.data.redis.autoconfigure.DataRedisConnectionDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 결제 세션·멱등성용 StringRedisTemplate과 처리율 제한용 Bucket4j 연결 구성.
 */
@Configuration
public class RedisConfig {

    /** 세션과 멱등성 레코드의 문자열 저장용 Redis 템플릿 제공. */
    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory connectionFactory) {
        return new StringRedisTemplate(connectionFactory);
    }

    /** Spring Boot 연결 정보와 Testcontainers 동적 포트를 반영한 Bucket4j Lettuce 클라이언트 제공. */
    @Bean
    public RedisClient redisClient(DataRedisConnectionDetails connectionDetails) {
        DataRedisConnectionDetails.Standalone standalone = connectionDetails.getStandalone();
        return RedisClient.create(RedisURI.builder()
                .withHost(standalone.getHost())
                .withPort(standalone.getPort())
                .build());
    }

    /** 여러 인스턴스의 처리율 제한 상태 공유용 Redis ProxyManager 제공. */
    @Bean
    public ProxyManager<String> bucket4jProxyManager(RedisClient redisClient) {
        StatefulRedisConnection<String, byte[]> connection = redisClient.connect(
                RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE)
        );

        // 버킷 설정 기준의 Redis 키 만료 시각 관리
        return LettuceBasedProxyManager.builderFor(connection)
                .build();
    }
}
