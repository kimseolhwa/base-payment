package com.github.shkim.base.common.exception;

/**
 * 인증된 가맹점이 다른 가맹점의 리소스에 접근할 때 발생.
 */
public class MerchantAuthorizationException extends RuntimeException {

    public MerchantAuthorizationException(String message) {
        super(message);
    }
}
