package com.alibaba.order.extension.event;

public interface OrderEventHandler {
    boolean supports(OrderDomainEvent event);

    void handle(OrderDomainEvent event);
}
