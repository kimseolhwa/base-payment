package com.github.shkim.base.common.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * API 성공·실패 상태를 표준화하는 응답 코드와 다국어 메시지 키 정의.
 */
@Getter
@RequiredArgsConstructor
public enum ResponseCode {

    SUCCESS("0000", "response.success"),
    BAD_REQUEST("4000", "response.bad_request"),
    VALIDATION_ERROR("4001", "response.validation_error"),
    CONFLICT("4090", "response.conflict"),
    INTERNAL_SERVER_ERROR("9999", "response.server_error");

    private final String code;
    private final String messageKey;
}
