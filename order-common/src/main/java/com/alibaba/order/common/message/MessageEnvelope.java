package com.alibaba.order.common.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MessageEnvelope {
    private String messageId;
    private MessageType messageType;
    private String businessKey;
    private Long tenantId;
    private Long aggregateVersion;
    private String traceId;
    private Instant occurredAt;
    private String payload;
}
