package com.github.shkim.base.common.filter;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import lombok.Getter;
import org.springframework.util.StreamUtils;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * 필터에서 읽은 요청 본문의 컨트롤러·AOP 재사용을 위한 메모리 보관.
 * {@code @ModelAttribute} 값 유실 방지를 위한 Form 요청의 서블릿 파라미터 우선 파싱.
 */
@Getter
public class CachedBodyHttpServletRequest extends HttpServletRequestWrapper {

    private final byte[] cachedBody;

    /** 원본 요청 본문 캐싱. */
    public CachedBodyHttpServletRequest(HttpServletRequest request) throws IOException {
        super(request);

        // 승인 파라미터 유실 방지를 위한 서블릿 파라미터 우선 파싱
        if (request.getContentType() != null
                && request.getContentType().startsWith("application/x-www-form-urlencoded")) {
            request.getParameterMap();
            this.cachedBody = new byte[0];
            return;
        }

        // JSON 본문의 일회 저장 및 요청 처리 단계별 새 스트림 제공
        this.cachedBody = StreamUtils.copyToByteArray(request.getInputStream());
    }

    /** 캐싱한 본문 기반 새 입력 스트림 반환. */
    @Override
    public ServletInputStream getInputStream() {
        return new CachedBodyServletInputStream(this.cachedBody);
    }

    /** 캐싱한 본문 기반 새 Reader 반환. */
    @Override
    public BufferedReader getReader() {
        ByteArrayInputStream byteArrayInputStream = new ByteArrayInputStream(this.cachedBody);
        return new BufferedReader(new InputStreamReader(byteArrayInputStream, StandardCharsets.UTF_8));
    }

    /** 요청 지문과 로그 마스킹에 사용할 캐시 본문 반환. */
    public byte[] getCachedBody() {
        return this.cachedBody;
    }

    /** 캐시된 바이트 배열의 서블릿 입력 스트림 제공. */
    private static class CachedBodyServletInputStream extends ServletInputStream {
        private final ByteArrayInputStream buffer;

        public CachedBodyServletInputStream(byte[] contents) {
            this.buffer = new ByteArrayInputStream(contents);
        }
        @Override
        public int read() { return buffer.read(); }
        @Override
        public boolean isFinished() { return buffer.available() == 0; }
        @Override
        public boolean isReady() { return true; }
        @Override
        public void setReadListener(ReadListener listener) { throw new UnsupportedOperationException(); }
    }
}
