package com.alibaba.order.common.exception;

import com.alibaba.order.common.result.ErrorCode;

public class IdempotencyConflictException extends BusinessException {
    public IdempotencyConflictException(String message) {
        super(ErrorCode.CONFLICT, message);
    }
}
