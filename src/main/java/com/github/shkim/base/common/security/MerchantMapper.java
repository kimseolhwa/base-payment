package com.github.shkim.base.common.security;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 가맹점 API 키 인증용 MyBatis 매퍼.
 */
@Mapper
public interface MerchantMapper {

    String selectActiveMerchantIdBySecretKeyHash(@Param("secretKeyHash") String secretKeyHash);
}
