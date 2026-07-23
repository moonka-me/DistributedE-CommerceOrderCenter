package com.alibaba.order.extension.event;

import com.alibaba.order.common.message.MessageType;
import com.alibaba.order.entity.Order;
import lombok.Builder;
import lombok.Value;

import java.util.Map;

@Value
@Builder
public class OrderDomainEvent {
    MessageType messageType;
    String businessKey;
    Order order;
    Map<String, Object> payload;
}
