package com.alibaba.order.manager;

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
        streamBridge.send(topic, payload);
    }
}
