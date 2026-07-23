package com.alibaba.order.manager;

import com.alibaba.order.common.exception.DependencyException;
import com.alibaba.order.common.message.MessageEnvelope;
import com.alibaba.order.common.message.MessageType;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.stream.function.StreamBridge;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StreamBridgeMessagePublisherTest {
    @Test
    void shouldRejectFalseTransportResult() {
        StreamBridge streamBridge = mock(StreamBridge.class);
        when(streamBridge.send(eq("ORDER_CREATED"), any())).thenReturn(false);
        StreamBridgeMessagePublisher publisher = new StreamBridgeMessagePublisher(streamBridge);

        assertThrows(DependencyException.class,
            () -> publisher.publish("ORDER_CREATED", "ORD-1", "{}"));
    }

    @Test
    void shouldSendCompleteEnvelopeToTransport() {
        StreamBridge streamBridge = mock(StreamBridge.class);
        StreamBridgeMessagePublisher publisher = new StreamBridgeMessagePublisher(streamBridge);
        MessageEnvelope envelope = MessageEnvelope.builder()
            .messageId("msg-1")
            .messageType(MessageType.ORDER_CREATED)
            .businessKey("ORD-1")
            .tenantId(7L)
            .aggregateVersion(3L)
            .traceId("trace-1")
            .occurredAt(Instant.parse("2026-07-23T06:00:00Z"))
            .payload("{\"orderNo\":\"ORD-1\"}")
            .build();
        when(streamBridge.send("ORDER_CREATED", envelope)).thenReturn(true);

        publisher.publish(envelope);

        verify(streamBridge).send("ORDER_CREATED", envelope);
    }
}
