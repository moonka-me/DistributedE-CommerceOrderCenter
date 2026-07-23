package com.alibaba.order.manager;

import com.alibaba.order.common.exception.DependencyException;
import com.alibaba.order.common.message.MessageEnvelope;
import com.alibaba.order.common.message.MessagePublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "order.message", name = "publisher", havingValue = "stream")
public class StreamBridgeMessagePublisher implements MessagePublisher {
    private final StreamBridge streamBridge;

    @Override
    public void publish(String topic, String businessKey, String payload) {
        send(topic, payload);
    }

    @Override
    public void publish(MessageEnvelope envelope) {
        if (envelope == null || envelope.getMessageType() == null) {
            throw new IllegalArgumentException("message envelope and type are required");
        }
        send(envelope.getMessageType().name(), envelope);
    }

    private void send(String destination, Object message) {
        try {
            if (!streamBridge.send(destination, message)) {
                throw new DependencyException("message transport rejected delivery");
            }
        } catch (DependencyException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new DependencyException("message transport rejected delivery", exception);
        }
    }
}
