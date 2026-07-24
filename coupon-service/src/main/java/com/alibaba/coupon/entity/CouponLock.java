package com.alibaba.coupon.entity;

import com.alibaba.order.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_coupon_lock")
public class CouponLock extends BaseEntity {
    @TableId(value = "lock_id", type = IdType.ASSIGN_ID)
    private Long lockId;

    private Long couponId;
    private Long userId;
    private String orderNo;
    private String requestId;
    private String requestHash;
    private LocalDateTime expireTime;
    private State state;

    @Version
    private Integer version;

    public enum State {
        LOCKED,
        USED,
        RELEASED,
        EXPIRED
    }
}
