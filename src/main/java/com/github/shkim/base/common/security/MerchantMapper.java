package com.github.shkim.base.common.security;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

/**
 * 가맹점 API 키 인증용 MyBatis 매퍼.
 */
@Mapper
public interface MerchantMapper {

    MerchantApiKey selectValidApiKeyByHash(@Param("secretKeyHash") String secretKeyHash,
                                           @Param("now") LocalDateTime now);

    MerchantApiKey selectApiKeyForUpdate(@Param("keyId") String keyId,
                                         @Param("merchantId") String merchantId);

    int existsActiveMerchant(@Param("merchantId") String merchantId);

    int insertApiKey(MerchantApiKey apiKey);

    int transitionToGrace(@Param("keyId") String keyId,
                          @Param("merchantId") String merchantId,
                          @Param("graceExpiresAt") LocalDateTime graceExpiresAt,
                          @Param("replacedByKeyId") String replacedByKeyId);

    int revokeApiKey(@Param("keyId") String keyId,
                     @Param("merchantId") String merchantId,
                     @Param("revokedAt") LocalDateTime revokedAt);

    int updateLastUsedAt(@Param("keyId") String keyId, @Param("lastUsedAt") LocalDateTime lastUsedAt);

    int insertApiKeyEvent(@Param("keyId") String keyId,
                          @Param("merchantId") String merchantId,
                          @Param("eventType") String eventType,
                          @Param("eventDetail") String eventDetail,
                          @Param("eventAt") LocalDateTime eventAt);
}
