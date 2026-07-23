package com.alibaba.order.common.message;

import com.alibaba.order.common.exception.DependencyException;

@FunctionalInterface
public interface MessagePublisher {
    /**
     * Legacy transport extension point retained for source compatibility.
     * New callers should publish a MessageEnvelope so failures are normalized.
     */
    void publish(String topic, String businessKey, String payload);

    default void publish(MessageEnvelope envelope) {
        if (envelope == null || envelope.getMessageType() == null) {
            throw new IllegalArgumentException("message envelope and type are required");
        }
        try {
            publish(envelope.getMessageType().name(), envelope.getBusinessKey(), envelope.getPayload());
        } catch (DependencyException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new DependencyException("message transport rejected delivery", exception);
        }
    }

}
