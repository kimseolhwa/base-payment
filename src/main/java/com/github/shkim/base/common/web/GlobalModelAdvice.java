package com.github.shkim.base.common.web;

import org.slf4j.MDC;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Thymeleaf 화면의 공통 Model 데이터 주입용 컨트롤러 어드바이스.
 */
@ControllerAdvice
public class GlobalModelAdvice {

    /**
     * MDC의 trace_id를 화면 Model에 바인딩하여 후속 요청의 추적 식별자로 활용.
     *
     * @return 트랜잭션 추적 번호
     */
    @ModelAttribute("trace_id")
    public String addTraceIdToModel() {
        return MDC.get("trace_id");
    }
}
