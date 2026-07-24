package com.alibaba.order.mapper;

import com.alibaba.order.entity.Order;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface OrderMapper extends BaseMapper<Order> {
    @Select("""
        SELECT * FROM t_order
        WHERE tenant_id = #{tenantId}
          AND user_id = #{userId}
          AND channel = #{channel}
          AND create_request_id = #{createRequestId}
          AND deleted = 0
        LIMIT 1
        """)
    Order selectByCreateRequest(@Param("tenantId") Long tenantId,
                                @Param("userId") Long userId,
                                @Param("channel") String channel,
                                @Param("createRequestId") String createRequestId);

    @Select("""
        SELECT * FROM t_order
        WHERE status = -1
          AND update_time <= #{staleBefore}
          AND deleted = 0
        ORDER BY order_id ASC
        LIMIT #{limit}
        """)
    List<Order> selectStaleCreating(@Param("staleBefore") LocalDateTime staleBefore,
                                    @Param("limit") int limit);

    @Select("""
        SELECT * FROM t_order
        WHERE status = 0
          AND pay_expire_time <= #{now}
          AND deleted = 0
        ORDER BY order_id ASC
        LIMIT #{limit}
        """)
    List<Order> selectTimeoutPending(@Param("now") LocalDateTime now, @Param("limit") int limit);

    @Update("""
        UPDATE t_order
        SET status = #{nextStatus},
            version = version + 1,
            update_time = #{updateTime}
        WHERE tenant_id = #{tenantId}
          AND order_no = #{orderNo}
          AND status = #{expectedStatus}
          AND version = #{expectedVersion}
          AND deleted = 0
        """)
    int transition(@Param("tenantId") Long tenantId,
                   @Param("orderNo") String orderNo,
                   @Param("expectedStatus") Integer expectedStatus,
                   @Param("nextStatus") Integer nextStatus,
                   @Param("expectedVersion") Integer expectedVersion,
                   @Param("updateTime") LocalDateTime updateTime);

}
