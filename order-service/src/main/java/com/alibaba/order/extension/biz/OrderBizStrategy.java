package com.alibaba.order.extension.biz;

public interface OrderBizStrategy {
    boolean supports(OrderCreateContext context);

    default void beforeCreate(OrderCreateContext context) {
    }

    default void afterCreated(OrderCreateContext context) {
    }
}
