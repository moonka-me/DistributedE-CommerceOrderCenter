package com.alibaba.order.common.base;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class BaseEntity {
    private Long tenantId;
    private Long createUserId;
    private Long updateUserId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Integer deleted;
}
