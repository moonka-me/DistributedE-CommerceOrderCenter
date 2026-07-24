package com.alibaba.coupon.mapper;

import com.alibaba.coupon.entity.CouponLock;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface CouponLockMapper extends BaseMapper<CouponLock> {
    @Select("""
        SELECT * FROM t_coupon_lock
        WHERE tenant_id = #{tenantId}
          AND order_no = #{orderNo}
          AND coupon_id = #{couponId}
          AND deleted = 0
        LIMIT 1
        FOR UPDATE
        """)
    CouponLock selectByOrderCoupon(@Param("tenantId") Long tenantId,
                                   @Param("orderNo") String orderNo,
                                   @Param("couponId") Long couponId);

    @Update("""
        UPDATE t_coupon_lock
        SET state = #{nextState},
            version = version + 1,
            update_time = #{updateTime}
        WHERE lock_id = #{lockId}
          AND state = #{expectedState}
          AND version = #{expectedVersion}
          AND deleted = 0
        """)
    int transition(@Param("lockId") Long lockId,
                   @Param("expectedState") CouponLock.State expectedState,
                   @Param("expectedVersion") Integer expectedVersion,
                   @Param("nextState") CouponLock.State nextState,
                   @Param("updateTime") LocalDateTime updateTime);

    @Select("""
        SELECT * FROM t_coupon_lock
        WHERE state = 'LOCKED'
          AND expire_time <= #{now}
          AND deleted = 0
        ORDER BY lock_id ASC
        LIMIT #{limit}
        """)
    List<CouponLock> selectExpiredLocked(@Param("now") LocalDateTime now,
                                         @Param("limit") int limit);
}
