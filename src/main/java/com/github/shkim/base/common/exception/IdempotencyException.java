package com.github.shkim.base.common.exception;

/** 멱등성 키 검증 실패, 요청 데이터 불일치 또는 동시 중복 요청에 사용. */
public class IdempotencyException extends RuntimeException {

    public IdempotencyException(String message) {
        super(message);
    }
}
