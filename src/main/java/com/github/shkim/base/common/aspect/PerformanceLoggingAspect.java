package com.github.shkim.base.common.aspect;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Controller와 MyBatis Mapper의 실행 시간 및 처리 상태 기록.
 * 민감정보 노출 방지를 위한 인자·반환값 제외 및 MDC 로그 패턴을 통한 trace_id 연결.
 */
@Aspect
@Component
@Slf4j
public class PerformanceLoggingAspect {

    private static final Logger SQL_LOGGER = LoggerFactory.getLogger("SQL_TRACE_LOGGER");

    private final long slowThresholdNanos;

    public PerformanceLoggingAspect(
            @Value("${app.performance-log.slow-threshold-ms:500}") long slowThresholdMillis) {
        if (slowThresholdMillis < 0) {
            throw new IllegalArgumentException("성능 로그 지연 임계치는 0 이상이어야 합니다.");
        }
        this.slowThresholdNanos = slowThresholdMillis * 1_000_000L;
    }

    /** Controller 메서드의 정상·지연·예외 처리 시간 기록. */
    @Around("execution(* com.github.shkim.base..controller..*(..))")
    public Object logController(ProceedingJoinPoint joinPoint) throws Throwable {
        return logExecution(joinPoint, "CONTROLLER", log);
    }

    /** 패키지 위치와 관계없이 {@code @Mapper} 선언 매퍼의 실행 시간 기록. */
    @Around("within(@org.apache.ibatis.annotations.Mapper *)")
    public Object logMapper(ProceedingJoinPoint joinPoint) throws Throwable {
        return logExecution(joinPoint, "MAPPER", SQL_LOGGER);
    }

    private Object logExecution(ProceedingJoinPoint joinPoint, String layer, Logger logger) throws Throwable {
        // 벽시계 변경의 영향을 피하기 위한 단조 증가 시계 기반 경과 시간 측정
        long startedAt = System.nanoTime();
        String target = joinPoint.getSignature().getDeclaringType().getSimpleName()
                + "." + joinPoint.getSignature().getName();

        try {
            Object result = joinPoint.proceed();
            long elapsedNanos = System.nanoTime() - startedAt;
            if (elapsedNanos >= slowThresholdNanos) {
                logger.warn("[Performance] layer={} target={} status=SLOW elapsedMs={}",
                        layer, target, elapsedMillis(elapsedNanos));
            } else {
                logger.info("[Performance] layer={} target={} status=SUCCESS elapsedMs={}",
                        layer, target, elapsedMillis(elapsedNanos));
            }
            return result;
        } catch (Throwable throwable) {
            long elapsedNanos = System.nanoTime() - startedAt;
            logger.error("[Performance] layer={} target={} status=ERROR elapsedMs={} exception={}",
                    layer, target, elapsedMillis(elapsedNanos), throwable.getClass().getSimpleName());
            // 기존 예외 처리 흐름 유지를 위한 원본 예외 전달
            throw throwable;
        }
    }

    private String elapsedMillis(long elapsedNanos) {
        return String.format(Locale.ROOT, "%.3f", elapsedNanos / 1_000_000.0);
    }
}
