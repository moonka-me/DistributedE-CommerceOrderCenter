package com.alibaba.order.common.message;

public interface MessagePublisher {
    void publish(String topic, String businessKey, String payload);
}
