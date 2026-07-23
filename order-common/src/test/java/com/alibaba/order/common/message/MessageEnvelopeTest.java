package com.alibaba.order.common.message;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MessageEnvelopeTest {
    @Test
    void shouldCarryRoutingTenantOrderingAndTraceMetadata() {
        Instant occurredAt = Instant.parse("2026-07-23T03:00:00Z");
        MessageEnvelope envelope = MessageEnvelope.builder()
            .messageId("msg-1")
            .messageType(MessageType.ORDER_CREATED)
            .businessKey("ORD-1")
            .tenantId(7L)
            .aggregateVersion(3L)
            .traceId("trace-1")
            .occurredAt(occurredAt)
            .payload("{\"orderNo\":\"ORD-1\"}")
            .build();

        assertEquals("msg-1", envelope.getMessageId());
        assertEquals(MessageType.ORDER_CREATED, envelope.getMessageType());
        assertEquals("ORD-1", envelope.getBusinessKey());
        assertEquals(7L, envelope.getTenantId());
        assertEquals(3L, envelope.getAggregateVersion());
        assertEquals("trace-1", envelope.getTraceId());
        assertEquals(occurredAt, envelope.getOccurredAt());
    }
}
