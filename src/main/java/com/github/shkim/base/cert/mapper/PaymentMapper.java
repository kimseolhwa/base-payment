package com.github.shkim.base.cert.mapper;

import org.apache.ibatis.annotations.Mapper;

import java.util.Map;

/** 승인된 결제 원장 저장용 MyBatis 매퍼 인터페이스 */
@Mapper
public interface PaymentMapper {

    /**
     * 결제 승인 완료 건의 payment_history 테이블 저장
     *
     * @param params 최종 결제 승인 정보 (세션 정보 + 카드 정보)
     * @return INSERT 성공 시 1 반환
     */
    int insertPaymentHistory(Map<String, Object> params);
}
