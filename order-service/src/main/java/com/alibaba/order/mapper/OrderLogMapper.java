package com.alibaba.order.mapper;

import com.alibaba.order.entity.OrderLog;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface OrderLogMapper extends BaseMapper<OrderLog> {
    @Select("""
        SELECT * FROM t_order_log
        WHERE tenant_id = #{tenantId}
          AND order_no = #{orderNo}
          AND event = #{event}
          AND request_id = #{requestId}
          AND deleted = 0
        LIMIT 1
        """)
    OrderLog selectByRequest(@Param("tenantId") Long tenantId,
                             @Param("orderNo") String orderNo,
                             @Param("event") String event,
                             @Param("requestId") String requestId);
}
