package com.alibaba.order.service;

import com.alibaba.order.dto.CreateOrderRequest;
import com.alibaba.order.entity.Order;

public interface OrderService {
    /**
     * 创建订单
     */
    Order createOrder(CreateOrderRequest request);
    
    /**
     * 根据订单号查询订单
     */
    Order getOrderByOrderNo(String orderNo);
    
    /**
     * 根据订单ID查询订单
     */
    Order getOrderById(Long orderId);
    
    /**
     * 更新订单状态
     */
    void updateOrderStatus(String orderNo, Integer status);
}
