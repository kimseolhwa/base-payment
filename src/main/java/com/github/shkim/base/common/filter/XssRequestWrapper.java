package com.github.shkim.base.common.filter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.util.StringUtils;

import java.util.Arrays;

/**
 * Form·쿼리 파라미터와 헤더 값에서 허용하지 않는 HTML 태그 제거.
 * JSON 요청 본문은 처리 대상에서 제외.
 */
public class XssRequestWrapper extends HttpServletRequestWrapper {

    public XssRequestWrapper(HttpServletRequest request) {
        super(request);
    }

    /** Jsoup의 빈 허용 목록을 적용한 문자열의 HTML 태그 제거. */
    private String cleanXSS(String value) {
        if (!StringUtils.hasText(value)) return value;
        // HTML 태그를 제외한 텍스트 내용만 유지
        return Jsoup.clean(value, Safelist.none());
    }

    /** 같은 이름으로 전달된 모든 파라미터 값에 동일한 정제 규칙 적용. */
    @Override
    public String[] getParameterValues(String parameter) {
        String[] values = super.getParameterValues(parameter);
        if (values == null) return null;

        return Arrays.stream(values)
                .map(this::cleanXSS)
                .toArray(String[]::new);
    }

    /** 단일 요청 파라미터 값 정제. */
    @Override
    public String getParameter(String parameter) {
        return cleanXSS(super.getParameter(parameter));
    }

    /** 요청 헤더 값 정제. */
    @Override
    public String getHeader(String name) {
        return cleanXSS(super.getHeader(name));
    }
}
