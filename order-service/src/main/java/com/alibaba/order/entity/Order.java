package com.alibaba.order.entity;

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
@TableName("t_order")
public class Order extends BaseEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private Long orderId;

    private String orderNo;
    private Long userId;
    private String channel;
    private String createRequestId;
    private String requestHash;
    private Long couponId;
    private BigDecimal totalAmount;
    private BigDecimal discountAmount;
    private BigDecimal payAmount;
    private Integer status;
    private String paymentNo;
    private String address;
    private String remark;
    private LocalDateTime payExpireTime;
    private String closeReason;

    @Version
    private Integer version;
}
