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
            update_time = #{updateTime}
        WHERE order_no = #{orderNo}
          AND status = #{currentStatus}
          AND deleted = 0
        """)
    int updateStatusIfCurrent(@Param("orderNo") String orderNo,
                              @Param("currentStatus") Integer currentStatus,
                              @Param("nextStatus") Integer nextStatus,
                              @Param("updateTime") LocalDateTime updateTime);
}
