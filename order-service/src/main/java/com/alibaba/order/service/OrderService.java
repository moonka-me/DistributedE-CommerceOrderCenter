package com.alibaba.order.service;

import com.alibaba.order.common.base.PageQuery;
import com.alibaba.order.common.base.PageResult;
import com.alibaba.order.dto.CreateOrderRequest;
import com.alibaba.order.dto.PayOrderRequest;
import com.alibaba.order.dto.RefundOrderRequest;
import com.alibaba.order.entity.Order;

public interface OrderService {
    Order createOrder(CreateOrderRequest request);

    Order getOrderByOrderNo(String orderNo);

    Order getOrderById(Long orderId);

    PageResult<Order> pageOrders(PageQuery pageQuery);

    void paySuccess(String orderNo, PayOrderRequest request);

    void cancel(String orderNo, String requestId);

    void applyRefund(String orderNo, RefundOrderRequest request);

    void refundSuccess(String orderNo, RefundOrderRequest request);

    int closeTimeoutOrders(int limit);
}
