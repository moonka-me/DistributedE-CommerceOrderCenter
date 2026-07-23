package com.alibaba.order.common.message;

import com.alibaba.order.common.exception.DependencyException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MessagePublisherTest {
    @Test
    void shouldRemainUsableAsFunctionalInterfaceForLegacyPublishers() {
        MessagePublisher publisher = (topic, businessKey, payload) -> {
        };

        publisher.publish(MessageEnvelope.builder()
            .messageType(MessageType.ORDER_CREATED)
            .businessKey("ORD-1")
            .payload("{}")
            .build());
    }

    @Test
    void shouldTranslateTransportFailureToDependencyException() {
        MessagePublisher publisher = new MessagePublisher() {
            @Override
            public void publish(String topic, String businessKey, String payload) {
                throw new IllegalStateException("broker unavailable");
            }
        };
        MessageEnvelope envelope = MessageEnvelope.builder()
            .messageType(MessageType.ORDER_CREATED)
            .businessKey("ORD-1")
            .payload("{}")
            .build();

        DependencyException exception = assertThrows(DependencyException.class,
            () -> publisher.publish(envelope));

        assertEquals("message transport rejected delivery", exception.getMessage());
        assertInstanceOf(IllegalStateException.class, exception.getCause());
    }

    @Test
    void shouldPreserveDependencyExceptionFromTransport() {
        DependencyException expected = new DependencyException("broker rejected delivery");
        MessagePublisher publisher = new MessagePublisher() {
            @Override
            public void publish(String topic, String businessKey, String payload) {
                throw expected;
            }
        };

        DependencyException actual = assertThrows(DependencyException.class,
            () -> publisher.publish(MessageEnvelope.builder()
                .messageType(MessageType.ORDER_CREATED)
                .build()));

        assertEquals(expected, actual);
    }
}
