package com.alibaba.order.common.statemachine;

import com.alibaba.order.common.constant.OrderStatus;
import com.alibaba.order.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderStateMachineTest {
    private final OrderStateMachine stateMachine = new OrderStateMachine();

    @Test
    void shouldSupportEveryLegalBaselineTransition() {
        assertEquals(OrderStatus.PENDING,
            stateMachine.transit(OrderStatus.CREATING, OrderEvent.CREATE_SUCCESS));
        assertEquals(OrderStatus.CREATE_FAILED,
            stateMachine.transit(OrderStatus.CREATING, OrderEvent.CREATE_FAIL));
        assertEquals(OrderStatus.PAID,
            stateMachine.transit(OrderStatus.PENDING, OrderEvent.PAY_SUCCESS));
        assertEquals(OrderStatus.CANCELLED,
            stateMachine.transit(OrderStatus.PENDING, OrderEvent.CANCEL));
        assertEquals(OrderStatus.CLOSED,
            stateMachine.transit(OrderStatus.PENDING, OrderEvent.TIMEOUT_CLOSE));
        assertEquals(OrderStatus.SHIPPED,
            stateMachine.transit(OrderStatus.PAID, OrderEvent.DELIVER));
        assertEquals(OrderStatus.REFUNDING,
            stateMachine.transit(OrderStatus.PAID, OrderEvent.REFUND_APPLY));
        assertEquals(OrderStatus.REFUNDED,
            stateMachine.transit(OrderStatus.REFUNDING, OrderEvent.REFUND_SUCCESS));
        assertEquals(OrderStatus.PAID,
            stateMachine.transit(OrderStatus.REFUNDING, OrderEvent.REFUND_FAIL));
        assertEquals(OrderStatus.COMPLETED,
            stateMachine.transit(OrderStatus.SHIPPED, OrderEvent.COMPLETE));
    }

    @Test
    void shouldRejectIllegalTerminalAndOutOfOrderTransitions() {
        assertThrows(BusinessException.class,
            () -> stateMachine.transit(OrderStatus.CANCELLED, OrderEvent.PAY_SUCCESS));
        assertThrows(BusinessException.class,
            () -> stateMachine.transit(OrderStatus.CLOSED, OrderEvent.PAY_SUCCESS));
        assertThrows(BusinessException.class,
            () -> stateMachine.transit(OrderStatus.PENDING, OrderEvent.REFUND_SUCCESS));
        assertThrows(BusinessException.class,
            () -> stateMachine.transit(OrderStatus.REFUNDING, OrderEvent.COMPLETE));
        assertThrows(BusinessException.class,
            () -> stateMachine.transit(OrderStatus.COMPLETED, OrderEvent.REFUND_APPLY));
        assertThrows(BusinessException.class,
            () -> stateMachine.transit(OrderStatus.CREATE_FAILED, OrderEvent.CREATE_SUCCESS));
    }
}
