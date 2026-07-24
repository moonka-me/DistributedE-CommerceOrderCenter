package com.alibaba.order.entity;

import com.alibaba.order.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_order_log")
public class OrderLog extends BaseEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private Long logId;

    private String orderNo;
    private Long userId;
    private String requestId;
    private Integer fromStatus;
    private Integer toStatus;
    private String event;
    private String operatorType;
    private String operatorId;
    private String remark;
    private String traceId;
}
