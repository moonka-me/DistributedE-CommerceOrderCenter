package com.alibaba.order.common.statemachine;

public enum OrderEvent {
    PAY_SUCCESS,
    DELIVER,
    COMPLETE,
    CANCEL,
    TIMEOUT_CLOSE,
    REFUND_APPLY,
    REFUND_SUCCESS
}
