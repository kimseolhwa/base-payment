package com.github.shkim.base.noti.mapper;

import com.github.shkim.base.noti.domain.NotiOutbox;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface NotiMapper {
    int insertNotiHistory(NotiOutbox outbox);

    NotiOutbox findClaimedById(@Param("seq") long seq, @Param("leaseToken") String leaseToken);

    List<Long> findRetryableIds(@Param("maxAttempts") int maxAttempts, @Param("limit") int limit);

    int claimForDelivery(@Param("seq") long seq,
                         @Param("maxAttempts") int maxAttempts,
                         @Param("leaseUntil") LocalDateTime leaseUntil,
                         @Param("leaseToken") String leaseToken);

    int markSuccess(@Param("seq") long seq, @Param("leaseToken") String leaseToken);

    int markFailed(@Param("seq") long seq,
                   @Param("leaseToken") String leaseToken,
                   @Param("lastError") String lastError,
                   @Param("nextAttemptAt") LocalDateTime nextAttemptAt);
}
