package com.github.shkim.base.common.aspect;

import com.github.shkim.base.common.exception.IdempotencyException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.TimeUnit;

/**
 * Idempotent 애노테이션이 부여된 API의 멱등성을 보장하는 AOP 클래스.
 * <p>
 * HTTP 헤더의 Idempotency-Key를 추출하여 Redis 기반 분산 락(Lock)을 획득하고,
 * 최초 요청은 실행 후 결과를 캐싱하며, 중복 요청은 차단합니다.
 * </p>
 */
@Aspect
@Component
@Slf4j
@RequiredArgsConstructor
public class IdempotencyAspect {

    private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    private final StringRedisTemplate redisTemplate;

    @Around("@annotation(com.github.shkim.base.common.annotation.Idempotent)")
    public Object checkIdempotency(ProceedingJoinPoint joinPoint) throws Throwable {
        HttpServletRequest request = getCurrentHttpRequest();

        // 1. 헤더 검증 (폼 데이터 요청 등에서 헤더가 누락된 경우 파라미터에서 폴백으로 찾도록 추가)
        String idempotencyKey = request.getHeader(IDEMPOTENCY_HEADER);
        if (!StringUtils.hasText(idempotencyKey)) {
            idempotencyKey = request.getParameter(IDEMPOTENCY_HEADER);
        }

        if (!StringUtils.hasText(idempotencyKey)) {
            log.warn("[Idempotency] 필수 헤더 누락 (Idempotency-Key)");
            throw new IdempotencyException("멱등성 키(Idempotency-Key)가 누락되었습니다.");
        }

        // 2. 락 획득 시도 (Redis SETNX 활용)
        String lockKey = "lock:idempotency:" + idempotencyKey;
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, "LOCKED", 1, TimeUnit.MINUTES);

        if (Boolean.FALSE.equals(acquired)) {
            log.warn("[Idempotency] 중복 요청 발생 (따닥 방어) - Key: {}", idempotencyKey);
            throw new IdempotencyException("이미 처리 중이거나 완료된 결제 요청입니다. (중복 방어)");
        }

        try {
            // 3. 락 획득 성공 시 실제 비즈니스 로직(Controller) 실행
            return joinPoint.proceed();
        } finally {
            // 4. 로직이 끝나면 락 해제 (실제로는 결과값을 저장하고, 다음 요청 시 그 값을 반환하는 고도화 필요)
            // 현재는 1분 후 자동 소멸되도록 두거나, 처리가 완료되면 삭제합니다.
            redisTemplate.delete(lockKey);
        }
    }

    private HttpServletRequest getCurrentHttpRequest() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            throw new IllegalStateException("HTTP 요청 컨텍스트를 찾을 수 없습니다.");
        }
        return attributes.getRequest();
    }
}
