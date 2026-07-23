package com.alibaba.order.common.statemachine;

public enum OrderEvent {
    CREATE_SUCCESS,
    CREATE_FAIL,
    PAY_SUCCESS,
    DELIVER,
    COMPLETE,
    CANCEL,
    TIMEOUT_CLOSE,
    REFUND_APPLY,
    REFUND_SUCCESS,
    REFUND_FAIL
}
