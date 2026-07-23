package com.alibaba.order.common.constant;

import lombok.Getter;

@Getter
public enum OrderStatus {
    CREATING(-1, "creating"),
    PENDING(0, "pending payment"),
    PAID(1, "paid"),
    SHIPPED(2, "shipped"),
    COMPLETED(3, "completed"),
    REFUNDING(4, "refunding"),
    REFUNDED(5, "refunded"),
    CANCELLED(6, "cancelled"),
    CLOSED(7, "closed"),
    CREATE_FAILED(8, "create failed");

    private final Integer code;
    private final String desc;

    OrderStatus(Integer code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static OrderStatus fromCode(Integer code) {
        for (OrderStatus status : values()) {
            if (status.getCode().equals(code)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Invalid order status code: " + code);
    }
}
