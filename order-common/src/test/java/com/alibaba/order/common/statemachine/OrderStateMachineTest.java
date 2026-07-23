package com.alibaba.order.common.statemachine;

import com.alibaba.order.common.constant.OrderStatus;
import com.alibaba.order.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderStateMachineTest {
    private final OrderStateMachine stateMachine = new OrderStateMachine();

    @Test
    void shouldTransitByDefinedRules() {
        assertEquals(OrderStatus.PAID, stateMachine.transit(OrderStatus.PENDING, OrderEvent.PAY_SUCCESS));
        assertEquals(OrderStatus.CLOSED, stateMachine.transit(OrderStatus.PENDING, OrderEvent.TIMEOUT_CLOSE));
        assertEquals(OrderStatus.REFUNDING, stateMachine.transit(OrderStatus.PAID, OrderEvent.REFUND_APPLY));
        assertEquals(OrderStatus.REFUNDED, stateMachine.transit(OrderStatus.REFUNDING, OrderEvent.REFUND_SUCCESS));
    }

    @Test
    void shouldRejectIllegalTransition() {
        assertThrows(BusinessException.class, () -> stateMachine.transit(OrderStatus.CANCELLED, OrderEvent.PAY_SUCCESS));
        assertThrows(BusinessException.class, () -> stateMachine.transit(OrderStatus.PENDING, OrderEvent.REFUND_SUCCESS));
    }
}
