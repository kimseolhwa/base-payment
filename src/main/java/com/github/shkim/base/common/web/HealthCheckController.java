package com.github.shkim.base.common.web;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 상태 파일과 DB 연결 확인을 통한 L4 로드밸런서의 서비스 가능 여부 반환.
 * 배포 중 상태 파일 제거를 통한 DB 상태와 무관한 트래픽 대상 제외 지원.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class HealthCheckController {

    private final JdbcTemplate jdbcTemplate;

    // 프로젝트 루트를 기본 경로로 사용하며 배포 환경에서는 외부 설정으로 변경 가능
    @Value("${health.check.file.path:./l4check.txt}")
    private String healthCheckFilePath;

    /** 상태 파일과 DB의 순차 확인 및 정상 상태에서만 200 응답 반환. */
    @GetMapping("/health")
    public ResponseEntity<String> checkHealth() {
        // DB 정상 여부와 무관한 L4 대상 제외를 위한 상태 파일 확인
        Path healthFile = Paths.get(healthCheckFilePath);
        if (!Files.exists(healthFile)) {
            log.warn("[Health Check] L4 check file not found. Path: {}", healthCheckFilePath);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("MAINTENANCE");
        }

        try {
            Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            if (result != null && result == 1) {
                return ResponseEntity.ok("OK");
            } else {
                throw new RuntimeException("DB returned unexpected result.");
            }
        } catch (Exception e) {
            log.error("[Health Check] DB connection failed.", e);
            // DB 연결 장애 시 신규 요청 차단을 위한 503 반환
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("DB_ERROR");
        }
    }
}
