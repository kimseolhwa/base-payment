package com.github.shkim.base.common.exception;

import com.github.shkim.base.common.util.MessageUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;

/**
 * 결제창 Controller에서 발생한 예외의 Thymeleaf 오류 화면 변환.
 * JSON API 예외와 분리하기 위한 View Controller로의 적용 대상 제한.
 */
@Slf4j
@ControllerAdvice(assignableTypes = {com.github.shkim.base.cert.controller.CertViewController.class})
@RequiredArgsConstructor
public class GlobalViewExceptionHandler {

    private final MessageUtils messageUtils;

    @ExceptionHandler(DataNotFoundException.class)
    public ModelAndView handleDataNotFoundException(DataNotFoundException e, HttpServletRequest request) {
        log.warn("[View Data Not Found] {}", e.getMessage());
        String resMsg = messageUtils.getMessage(ResponseCode.BAD_REQUEST.getMessageKey());
        return createErrorView(HttpStatus.BAD_REQUEST, ResponseCode.BAD_REQUEST.getCode(), resMsg, "error/400");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ModelAndView handleValidationException(MethodArgumentNotValidException e, HttpServletRequest request) {
        String errorMessage = e.getBindingResult().getAllErrors().getFirst().getDefaultMessage();
        log.warn("[View Validation Error] {}", errorMessage);
        return createErrorView(HttpStatus.BAD_REQUEST, ResponseCode.VALIDATION_ERROR.getCode(), errorMessage, "error/400");
    }

    @ExceptionHandler(IdempotencyException.class)
    public ModelAndView handleIdempotencyException(IdempotencyException e, HttpServletRequest request) {
        log.warn("[View Idempotency Error] {}", e.getMessage());
        String resMsg = messageUtils.getMessage(ResponseCode.CONFLICT.getMessageKey());
        return createErrorView(HttpStatus.CONFLICT, ResponseCode.CONFLICT.getCode(), resMsg, "error/400");
    }

    @ExceptionHandler(Exception.class)
    public ModelAndView handleAllException(Exception e, HttpServletRequest request) {
        String traceId = (String) request.getAttribute("traceId");
        log.error("[View System Error] TraceID: {} | URI: {} {} | Message: {}",
                traceId, request.getMethod(), request.getRequestURI(), e.getMessage(), e);

        String resMsg = messageUtils.getMessage(ResponseCode.INTERNAL_SERVER_ERROR.getMessageKey());
        return createErrorView(HttpStatus.INTERNAL_SERVER_ERROR, ResponseCode.INTERNAL_SERVER_ERROR.getCode(), resMsg, "error/500");
    }

    private ModelAndView createErrorView(HttpStatus status, String resCd, String resMsg, String viewName) {
        ModelAndView mav = new ModelAndView(viewName);
        mav.addObject("resCd", resCd);
        mav.addObject("resMsg", resMsg);
        mav.setStatus(status);
        return mav;
    }
}
