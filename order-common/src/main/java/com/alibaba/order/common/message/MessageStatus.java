package com.alibaba.order.common.message;

import lombok.Getter;

@Getter
public enum MessageStatus {
    INIT(0),
    SENT(1),
    FAILED(2);

    private final int code;

    MessageStatus(int code) {
        this.code = code;
    }
}
