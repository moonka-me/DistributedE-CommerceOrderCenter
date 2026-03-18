package com.alibaba.order.controller;

import com.alibaba.order.common.result.Result;
import com.alibaba.order.dto.CreateOrderRequest;
import com.alibaba.order.entity.Order;
import com.alibaba.order.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

/**
 * 订单控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/order")
@RequiredArgsConstructor
public class OrderController {
    
    private final OrderService orderService;

    /**
     * 创建订单
     */
    @PostMapping("/create")
    public Result<Order> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        log.info("创建订单请求: userId={}, productId={}, quantity={}", 
            request.getUserId(), request.getProductId(), request.getQuantity());
        
        Order order = orderService.createOrder(request);
        return Result.success("订单创建成功", order);
    }

    /**
     * 根据订单号查询订单
     */
    @GetMapping("/{orderNo}")
    public Result<Order> getOrder(@PathVariable String orderNo) {
        Order order = orderService.getOrderByOrderNo(orderNo);
        if (order == null) {
            return Result.fail("订单不存在");
        }
        return Result.success(order);
    }

    /**
     * 更新订单状态
     */
    @PutMapping("/{orderNo}/status")
    public Result<Void> updateOrderStatus(
            @PathVariable String orderNo,
            @RequestParam Integer status) {
        orderService.updateOrderStatus(orderNo, status);
        return Result.success();
    }
}
