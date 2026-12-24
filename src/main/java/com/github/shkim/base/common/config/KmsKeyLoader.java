package com.github.shkim.base.common.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 애플리케이션 기동 시 도메인별 모의 암호화 키의 메모리 적재.
 * 실제 KMS 호출은 미구현이며 운영 환경에서는 키 로딩 방식 교체 필요.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KmsKeyLoader implements ApplicationRunner {

    private final KmsProperties kmsProperties;
    private final RestClient restClient;

    public static final ConcurrentHashMap<String, String> KEY_CACHE = new ConcurrentHashMap<>();

    /** 스프링 컨텍스트 준비 후 설정된 key-set별 모의 키 적재. */
    @Override
    public void run(ApplicationArguments args) {
        log.info("[KMS] 기동 시 암복호화 키 로드 시작... (KMS Server: {})", kmsProperties.serverUrl());

        if (CollectionUtils.isEmpty(kmsProperties.keySets())) {
            log.warn("[KMS] application.yml에 설정된 key-sets가 존재하지 않습니다.");
            return;
        }

        for (Map.Entry<String, String> entry : kmsProperties.keySets().entrySet()) {
            String domain = entry.getKey();
            String keySetId = entry.getValue();

            try {
                // key-set 식별자 기반 로컬 모의 키 생성 및 RestClient를 실제 연동 확장 지점으로 유지
                String actualKey = "MOCK_SECRET_KEY_FOR_" + keySetId;

                KEY_CACHE.put(domain, actualKey);
                log.info("[KMS] {} 도메인 키 적재 완료 (KeySetId: {})", domain, keySetId);
            } catch (Exception e) {
                log.error("[KMS] {} 도메인 키 적재 실패.", domain, e);
                throw new IllegalStateException("KMS Key Load Failed");
            }
        }
    }
}
