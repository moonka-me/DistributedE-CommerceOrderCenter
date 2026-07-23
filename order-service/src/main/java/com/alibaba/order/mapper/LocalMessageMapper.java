package com.alibaba.order.mapper;

import com.alibaba.order.entity.LocalMessage;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface LocalMessageMapper extends BaseMapper<LocalMessage> {
    @Select("""
        SELECT * FROM t_local_msg
        WHERE status IN (0, 2)
          AND next_retry_time <= NOW()
        ORDER BY msg_id ASC
        LIMIT #{limit}
        """)
    List<LocalMessage> selectRetryable(@Param("limit") int limit);
}
