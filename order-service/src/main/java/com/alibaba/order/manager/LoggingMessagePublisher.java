package com.alibaba.order.manager;

import com.alibaba.order.common.message.MessagePublisher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnMissingBean(MessagePublisher.class)
public class LoggingMessagePublisher implements MessagePublisher {
    @Override
    public void publish(String topic, String businessKey, String payload) {
        log.info("Message published by logging adapter: topic={}, businessKey={}, payload={}",
            topic, businessKey, payload);
    }
}
