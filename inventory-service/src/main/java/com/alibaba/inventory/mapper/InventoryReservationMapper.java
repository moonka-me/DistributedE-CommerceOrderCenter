package com.alibaba.inventory.mapper;

import com.alibaba.inventory.entity.InventoryReservation;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface InventoryReservationMapper extends BaseMapper<InventoryReservation> {
    @Select("""
        SELECT * FROM t_inventory_reservation
        WHERE tenant_id = #{tenantId}
          AND order_no = #{orderNo}
          AND product_id = #{productId}
          AND deleted = 0
        LIMIT 1
        """)
    InventoryReservation selectByOrderProduct(@Param("tenantId") Long tenantId,
                                              @Param("orderNo") String orderNo,
                                              @Param("productId") Long productId);

    @Update("""
        UPDATE t_inventory_reservation
        SET state = #{nextState},
            version = version + 1,
            update_time = #{updateTime}
        WHERE reservation_id = #{reservationId}
          AND state = #{expectedState}
          AND version = #{expectedVersion}
          AND deleted = 0
        """)
    int transition(@Param("reservationId") Long reservationId,
                   @Param("expectedState") InventoryReservation.State expectedState,
                   @Param("expectedVersion") Integer expectedVersion,
                   @Param("nextState") InventoryReservation.State nextState,
                   @Param("updateTime") LocalDateTime updateTime);

    @Select("""
        SELECT * FROM t_inventory_reservation
        WHERE state = 'RESERVED'
          AND expire_time <= #{now}
          AND deleted = 0
        ORDER BY reservation_id ASC
        LIMIT #{limit}
        """)
    List<InventoryReservation> selectExpiredReserved(@Param("now") LocalDateTime now,
                                                     @Param("limit") int limit);
}
