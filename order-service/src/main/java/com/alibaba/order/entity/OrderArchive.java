package com.alibaba.order.entity;

import com.alibaba.order.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_order_archive")
public class OrderArchive extends BaseEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private Long archiveId;

    private Long orderId;
    private String orderNo;
    private Long userId;
    private String channel;
    private BigDecimal payAmount;
    private Integer status;
    private LocalDateTime orderCreateTime;
    private LocalDateTime archivedTime;
}
