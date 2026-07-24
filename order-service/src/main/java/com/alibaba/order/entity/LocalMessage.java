package com.alibaba.order.entity;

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
@TableName("t_local_msg")
public class LocalMessage extends BaseEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private Long msgId;

    private String messageId;
    private String dedupKey;
    private String destination;
    private String msgType;
    private String businessKey;
    private Long aggregateVersion;
    private String traceId;
    private String payload;
    private Integer status;
    private Integer retryCount;
    private LocalDateTime nextRetryTime;
    private String lastError;
    private LocalDateTime sentTime;
    private String lockedBy;
    private LocalDateTime lockedUntil;

    @Version
    private Integer version;
}
