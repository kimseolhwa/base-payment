package com.github.shkim.base.common.interceptor;

import com.github.shkim.base.common.exception.RateLimitException;
import com.github.shkim.base.common.web.ClientIpResolver;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 클라이언트 IP와 요청 URI 조합 기준의 Redis API 처리율 제한.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitInterceptor implements HandlerInterceptor {

    private final ProxyManager<String> proxyManager;
    private final ClientIpResolver clientIpResolver;

    // 여러 애플리케이션 인스턴스의 제한량 공유를 위한 Redis 버킷 사용
    private final Supplier<BucketConfiguration> configurationSupplier = () -> BucketConfiguration.builder()
            .addLimit(Bandwidth.builder()
                    .capacity(10)
                    .refillGreedy(10, Duration.ofSeconds(1))
                    .build())
            .build();

    @Override
    public boolean preHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull Object handler) {
        String clientIp = clientIpResolver.resolve(request);
        String uri = request.getRequestURI();
        
        // API별 호출량 분리를 위한 IP와 URI 조합 버킷 키 사용
        String bucketKey = "rate_limit:" + clientIp + ":" + uri;

        // 버킷 미존재 시 동일한 제한 정책으로 생성
        Bucket bucket = proxyManager.builder().build(bucketKey, configurationSupplier);

        if (bucket.tryConsume(1)) {
            return true;
        } else {
            log.warn("Rate limit exceeded for IP: {}, URI: {}", clientIp, uri);
            throw new RateLimitException("Too many requests from IP: " + clientIp);
        }
    }

}
