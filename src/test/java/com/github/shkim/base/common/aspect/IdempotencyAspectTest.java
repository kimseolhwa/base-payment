package com.github.shkim.base.common.aspect;

import com.github.shkim.base.common.exception.IdempotencyException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class IdempotencyAspectTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private ProceedingJoinPoint joinPoint;

    private IdempotencyAspect aspect;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        aspect = new IdempotencyAspect(redisTemplate);
        request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("멱등성 키가 없으면 요청을 거부한다")
    void rejectsMissingKey() {
        assertThatThrownBy(() -> aspect.checkIdempotency(joinPoint))
                .isInstanceOf(IdempotencyException.class);
    }

    @Test
    @DisplayName("이미 잠긴 멱등성 키는 중복 요청으로 거부한다")
    void rejectsLockedKey() {
        request.addHeader("Idempotency-Key", "duplicate-key");
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.setIfAbsent(
                "lock:idempotency:duplicate-key", "LOCKED", 1, TimeUnit.MINUTES)).willReturn(false);

        assertThatThrownBy(() -> aspect.checkIdempotency(joinPoint))
                .isInstanceOf(IdempotencyException.class);
    }

    @Test
    @DisplayName("잠금 획득 요청은 실행 후 잠금을 해제한다")
    void proceedsAndReleasesLock() throws Throwable {
        request.addHeader("Idempotency-Key", "new-key");
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.setIfAbsent(
                "lock:idempotency:new-key", "LOCKED", 1, TimeUnit.MINUTES)).willReturn(true);
        given(joinPoint.proceed()).willReturn("success");

        Object result = aspect.checkIdempotency(joinPoint);

        assertThat(result).isEqualTo("success");
        verify(redisTemplate).delete("lock:idempotency:new-key");
    }
}
