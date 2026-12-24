package com.github.shkim.base.common.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 같은 멱등성 키로 들어온 쓰기 요청의 중복 실행을 막는 API 메서드에 사용.
 * 실제 처리와 응답 재현은 IdempotencyAspect가 담당.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Idempotent {
}
