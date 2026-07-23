package com.alibaba.order.common.exception;

import com.alibaba.order.common.result.ErrorCode;

public class DependencyException extends BusinessException {
    public DependencyException(String message) {
        super(ErrorCode.DEPENDENCY_UNAVAILABLE, message);
    }

    public DependencyException(String message, Throwable cause) {
        super(ErrorCode.DEPENDENCY_UNAVAILABLE, message, cause);
    }
}
