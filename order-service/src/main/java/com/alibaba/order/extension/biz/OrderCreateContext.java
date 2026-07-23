package com.alibaba.order.extension.biz;

import com.alibaba.order.dto.CreateOrderRequest;
import com.alibaba.order.entity.Order;
import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class OrderCreateContext {
    CreateOrderRequest request;
    Order order;
}
