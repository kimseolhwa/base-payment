package com.github.shkim.base.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

/**
 * 모의 KMS 서버 주소와 도메인별 key-set 식별자 바인딩.
 * @param keySets 도메인별 key-set 식별자
 * @param serverUrl KMS 서버 주소
 */
@ConfigurationProperties(prefix = "app.kms")
public record KmsProperties(Map<String, String> keySets, String serverUrl) {
}
