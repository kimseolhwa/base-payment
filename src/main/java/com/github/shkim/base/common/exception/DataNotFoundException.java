package com.github.shkim.base.common.exception;

/**
 * 요청한 결제 세션이나 원장 데이터가 존재하지 않을 때 발생.
 * API와 View 예외 처리기를 통한 표준 오류 응답 변환.
 */
public class DataNotFoundException extends RuntimeException {

    public DataNotFoundException(String message) {
        super(message);
    }
}
