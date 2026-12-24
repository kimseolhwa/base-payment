package com.github.shkim.base.inquiry.mapper;

import com.github.shkim.base.inquiry.dto.InquiryRequests;
import org.apache.ibatis.annotations.Mapper;

import java.util.Map;

/** 가맹점과 주문 ID로 결제 원장을 조회하는 MyBatis 매퍼. */
@Mapper
public interface InquiryMapper {

    /** 가맹점 ID와 주문 ID가 모두 일치하는 결제 내역 한 건 조회. */
    Map<String, Object> selectPaymentDetail(InquiryRequests.PaymentDetailReq request);
}
