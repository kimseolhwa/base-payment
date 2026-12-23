package com.github.shkim.base.common.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class HealthCheckControllerTest {

    @TempDir
    Path tempDirectory;

    @Test
    @DisplayName("헬스체크 파일이 있어도 DB 연결이 실패하면 503을 반환한다")
    void returnsServiceUnavailableWhenDatabaseFails() throws Exception {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        HealthCheckController controller = new HealthCheckController(jdbcTemplate);
        Path healthFile = Files.createFile(tempDirectory.resolve("l4check.txt"));
        ReflectionTestUtils.setField(controller, "healthCheckFilePath", healthFile.toString());
        given(jdbcTemplate.queryForObject("SELECT 1", Integer.class))
                .willThrow(new DataAccessResourceFailureException("database unavailable"));

        // 파일 상태와 무관하게 DB 장애가 로드밸런서 제외 응답으로 변환되는지 확인한다.
        ResponseEntity<String> response = controller.checkHealth();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).isEqualTo("DB_ERROR");
    }
}
