package com.alibaba.order.extension.event;

import com.alibaba.order.common.message.ReliableMessageSender;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(Integer.MAX_VALUE)
@RequiredArgsConstructor
public class ReliableMessageOrderEventHandler implements OrderEventHandler {
    private final ReliableMessageSender reliableMessageSender;

    @Override
    public boolean supports(OrderDomainEvent event) {
        return true;
    }

    @Override
    public void handle(OrderDomainEvent event) {
        reliableMessageSender.saveAndPublish(event.getMessageType(), event.getBusinessKey(), event.getPayload());
    }
}
