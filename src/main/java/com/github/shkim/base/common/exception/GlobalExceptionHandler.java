package com.github.shkim.base.common.exception;

import com.github.shkim.base.common.util.MessageUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

/**
 * 결제 조회·통지·승인 REST API의 공통 JSON 예외 응답 처리.
 */
@Slf4j
@RestControllerAdvice(basePackages = {
        "com.github.shkim.base.inquiry",
        "com.github.shkim.base.noti",
        "com.github.shkim.base.cert" // CertApiController의 JSON 오류 응답 처리
})
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final MessageUtils messageUtils;

    @ExceptionHandler(DataNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleDataNotFoundException(DataNotFoundException e, HttpServletRequest request) {
        log.warn("[API Data Not Found] {}", e.getMessage());
        String resMsg = messageUtils.getMessage(ResponseCode.BAD_REQUEST.getMessageKey());
        return createJsonResponse(HttpStatus.BAD_REQUEST, ResponseCode.BAD_REQUEST.getCode(), resMsg);
    }

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidRequestException(InvalidRequestException e) {
        log.warn("[API Invalid Request] {}", e.getMessage());
        return createJsonResponse(
                HttpStatus.BAD_REQUEST,
                ResponseCode.VALIDATION_ERROR.getCode(),
                e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationException(MethodArgumentNotValidException e, HttpServletRequest request) {
        String errorMessage = e.getBindingResult().getAllErrors().getFirst().getDefaultMessage();
        log.warn("[API Validation Error] {}", errorMessage);
        return createJsonResponse(HttpStatus.BAD_REQUEST, ResponseCode.VALIDATION_ERROR.getCode(), errorMessage);
    }

    // HTML Form(@ModelAttribute) 바인딩 오류의 JSON 응답 처리
    @ExceptionHandler(BindException.class)
    public ResponseEntity<Map<String, Object>> handleBindException(BindException e, HttpServletRequest request) {
        String errorMessage = e.getBindingResult().getAllErrors().getFirst().getDefaultMessage();
        log.warn("[API Bind Validation Error] {}", errorMessage);
        return createJsonResponse(HttpStatus.BAD_REQUEST, ResponseCode.VALIDATION_ERROR.getCode(), errorMessage);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, Object>> handleMissingRequestParameter(
            MissingServletRequestParameterException e) {
        log.warn("[API Missing Parameter] {}", e.getParameterName());
        return createJsonResponse(
                HttpStatus.BAD_REQUEST,
                ResponseCode.VALIDATION_ERROR.getCode(),
                "필수 파라미터가 누락되었습니다: " + e.getParameterName());
    }

    @ExceptionHandler(IdempotencyException.class)
    public ResponseEntity<Map<String, Object>> handleIdempotencyException(IdempotencyException e, HttpServletRequest request) {
        log.warn("[API Idempotency Error] {}", e.getMessage());
        String resMsg = messageUtils.getMessage(ResponseCode.CONFLICT.getMessageKey());
        return createJsonResponse(HttpStatus.CONFLICT, ResponseCode.CONFLICT.getCode(), resMsg);
    }

    @ExceptionHandler(MerchantAuthorizationException.class)
    public ResponseEntity<Map<String, Object>> handleMerchantAuthorizationException(MerchantAuthorizationException e) {
        log.warn("[API Authorization Error] {}", e.getMessage());
        return createJsonResponse(HttpStatus.FORBIDDEN, "4030", "요청한 가맹점 리소스에 접근할 수 없습니다.");
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Map<String, Object>> handleDuplicateKeyException(DuplicateKeyException e) {
        log.warn("[API Duplicate Resource] 이미 처리된 주문입니다.");
        return createJsonResponse(HttpStatus.CONFLICT, ResponseCode.CONFLICT.getCode(), "이미 처리된 주문입니다.");
    }

    // 처리율 제한 초과 시 429 응답 처리
    @ExceptionHandler(RateLimitException.class)
    public ResponseEntity<Map<String, Object>> handleRateLimitException(RateLimitException e, HttpServletRequest request) {
        log.warn("[API Rate Limit Exceeded] {}", e.getMessage());
        return createJsonResponse(HttpStatus.TOO_MANY_REQUESTS, "4290", "Too many requests. Please try again later.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleAllException(Exception e, HttpServletRequest request) {
        String traceId = MDC.get("trace_id");
        log.error("[API System Error] TraceID: {} | URI: {} {} | Message: {}",
                traceId, request.getMethod(), request.getRequestURI(), e.getMessage(), e);

        String resMsg = messageUtils.getMessage(ResponseCode.INTERNAL_SERVER_ERROR.getMessageKey());
        return createJsonResponse(HttpStatus.INTERNAL_SERVER_ERROR, ResponseCode.INTERNAL_SERVER_ERROR.getCode(), resMsg);
    }

    private ResponseEntity<Map<String, Object>> createJsonResponse(HttpStatus status, String resCd, String resMsg) {
        Map<String, Object> response = new HashMap<>();
        response.put("res_cd", resCd);
        response.put("res_msg", resMsg);
        return new ResponseEntity<>(response, status);
    }
}
