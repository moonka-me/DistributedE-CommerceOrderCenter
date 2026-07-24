package com.alibaba.order.mapper;

import com.alibaba.order.entity.LocalMessage;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface LocalMessageMapper extends BaseMapper<LocalMessage> {
    List<LocalMessage> selectDue(@Param("now") LocalDateTime now, @Param("limit") int limit);

    int claim(@Param("msgId") Long msgId,
              @Param("expectedVersion") Integer expectedVersion,
              @Param("workerId") String workerId,
              @Param("lockedUntil") LocalDateTime lockedUntil,
              @Param("updateTime") LocalDateTime updateTime);

    int markSent(@Param("msgId") Long msgId,
                 @Param("expectedVersion") Integer expectedVersion,
                 @Param("sentTime") LocalDateTime sentTime,
                 @Param("updateTime") LocalDateTime updateTime);

    int markFailed(@Param("msgId") Long msgId,
                   @Param("expectedVersion") Integer expectedVersion,
                   @Param("nextStatus") Integer nextStatus,
                   @Param("retryCount") Integer retryCount,
                   @Param("nextRetryTime") LocalDateTime nextRetryTime,
                   @Param("lastError") String lastError,
                   @Param("updateTime") LocalDateTime updateTime);

    int requeueDead(@Param("msgId") Long msgId,
                    @Param("expectedVersion") Integer expectedVersion,
                    @Param("nextRetryTime") LocalDateTime nextRetryTime,
                    @Param("updateTime") LocalDateTime updateTime);

    @Deprecated
    @Select("""
        SELECT * FROM t_local_msg
        WHERE status IN (0, 2)
          AND next_retry_time <= NOW()
        ORDER BY msg_id ASC
        LIMIT #{limit}
        """)
    List<LocalMessage> selectRetryable(@Param("limit") int limit);
}
