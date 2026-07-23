package com.alibaba.order.common.statemachine;

import com.alibaba.order.common.constant.OrderStatus;
import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.result.ErrorCode;

import java.util.EnumMap;
import java.util.Map;

public class OrderStateMachine {
    private final Map<OrderStatus, Map<OrderEvent, OrderStatus>> rules = new EnumMap<>(OrderStatus.class);

    public OrderStateMachine() {
        allow(OrderStatus.CREATING, OrderEvent.CREATE_SUCCESS, OrderStatus.PENDING);
        allow(OrderStatus.CREATING, OrderEvent.CREATE_FAIL, OrderStatus.CREATE_FAILED);
        allow(OrderStatus.PENDING, OrderEvent.PAY_SUCCESS, OrderStatus.PAID);
        allow(OrderStatus.PENDING, OrderEvent.CANCEL, OrderStatus.CANCELLED);
        allow(OrderStatus.PENDING, OrderEvent.TIMEOUT_CLOSE, OrderStatus.CLOSED);
        allow(OrderStatus.PAID, OrderEvent.DELIVER, OrderStatus.SHIPPED);
        allow(OrderStatus.PAID, OrderEvent.REFUND_APPLY, OrderStatus.REFUNDING);
        allow(OrderStatus.SHIPPED, OrderEvent.COMPLETE, OrderStatus.COMPLETED);
        allow(OrderStatus.REFUNDING, OrderEvent.REFUND_SUCCESS, OrderStatus.REFUNDED);
        allow(OrderStatus.REFUNDING, OrderEvent.REFUND_FAIL, OrderStatus.PAID);
    }

    public OrderStatus transit(OrderStatus current, OrderEvent event) {
        OrderStatus next = rules.getOrDefault(current, Map.of()).get(event);
        if (next == null) {
            throw new BusinessException(ErrorCode.CONFLICT, "illegal order status transition");
        }
        return next;
    }

    public boolean canTransit(OrderStatus current, OrderEvent event) {
        return rules.getOrDefault(current, Map.of()).containsKey(event);
    }

    private void allow(OrderStatus from, OrderEvent event, OrderStatus to) {
        rules.computeIfAbsent(from, ignored -> new EnumMap<>(OrderEvent.class)).put(event, to);
    }
}
