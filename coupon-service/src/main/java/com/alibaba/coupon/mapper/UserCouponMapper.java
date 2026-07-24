package com.alibaba.coupon.mapper;

import com.alibaba.coupon.entity.UserCoupon;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface UserCouponMapper extends BaseMapper<UserCoupon> {
    @Select("""
        SELECT * FROM t_user_coupon
        WHERE tenant_id = #{tenantId}
          AND user_id = #{userId}
          AND coupon_id = #{couponId}
          AND deleted = 0
        LIMIT 1
        FOR UPDATE
        """)
    UserCoupon selectByTenantUserCoupon(@Param("tenantId") Long tenantId,
                                        @Param("userId") Long userId,
                                        @Param("couponId") Long couponId);

    @Update("""
        UPDATE t_user_coupon
        SET state = #{nextState},
            version = version + 1,
            update_time = #{updateTime}
        WHERE user_coupon_id = #{userCouponId}
          AND state = #{expectedState}
          AND version = #{expectedVersion}
          AND deleted = 0
        """)
    int transition(@Param("userCouponId") Long userCouponId,
                   @Param("expectedState") UserCoupon.State expectedState,
                   @Param("expectedVersion") Integer expectedVersion,
                   @Param("nextState") UserCoupon.State nextState,
                   @Param("updateTime") LocalDateTime updateTime);
}
