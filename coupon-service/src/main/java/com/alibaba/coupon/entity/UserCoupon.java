package com.alibaba.coupon.entity;

import com.alibaba.order.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_user_coupon")
public class UserCoupon extends BaseEntity {
    @TableId(value = "user_coupon_id", type = IdType.ASSIGN_ID)
    private Long userCouponId;

    private Long couponId;
    private Long userId;
    private BigDecimal discountAmount;
    private BigDecimal minimumSpend;
    private LocalDateTime validFrom;
    private LocalDateTime validUntil;
    private State state;

    @Version
    private Integer version;

    public enum State {
        AVAILABLE,
        LOCKED,
        USED,
        RELEASED,
        EXPIRED
    }
}
