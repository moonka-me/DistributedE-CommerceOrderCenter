package com.alibaba.order.controller;

import com.alibaba.order.common.base.PageQuery;
import com.alibaba.order.common.base.PageResult;
import com.alibaba.order.common.result.Result;
import com.alibaba.order.dto.CreateOrderRequest;
import com.alibaba.order.dto.PayOrderRequest;
import com.alibaba.order.dto.RefundOrderRequest;
import com.alibaba.order.entity.Order;
import com.alibaba.order.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Slf4j
@Validated
@RestController
@RequestMapping("/api/order")
@RequiredArgsConstructor
public class OrderController {
    private final OrderService orderService;

    @PostMapping("/create")
    public Result<Order> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        log.info("Create order request: requestId={}, channel={}, itemCount={}",
            request.getRequestId(), request.getChannel(), request.getItems().size());
        return Result.success("order created", orderService.createOrder(request));
    }

    @GetMapping("/{orderNo}")
    public Result<Order> getOrder(@PathVariable String orderNo) {
        Order order = orderService.getOrderByOrderNo(orderNo);
        if (order == null) {
            return Result.fail(404, "order not found");
        }
        return Result.success(order);
    }

    @GetMapping
    public Result<PageResult<Order>> pageOrders(@Valid PageQuery pageQuery) {
        return Result.success(orderService.pageOrders(pageQuery));
    }

    @PostMapping("/{orderNo}/pay-success")
    public Result<Void> paySuccess(@PathVariable String orderNo, @Valid @RequestBody PayOrderRequest request) {
        orderService.paySuccess(orderNo, request);
        return Result.success();
    }

    @PostMapping("/{orderNo}/cancel")
    public Result<Void> cancel(@PathVariable String orderNo, @RequestParam @NotBlank String requestId) {
        orderService.cancel(orderNo, requestId);
        return Result.success();
    }

    @PostMapping("/{orderNo}/refund/apply")
    public Result<Void> applyRefund(@PathVariable String orderNo, @Valid @RequestBody RefundOrderRequest request) {
        orderService.applyRefund(orderNo, request);
        return Result.success();
    }

    @PostMapping("/{orderNo}/refund/success")
    public Result<Void> refundSuccess(@PathVariable String orderNo, @Valid @RequestBody RefundOrderRequest request) {
        orderService.refundSuccess(orderNo, request);
        return Result.success();
    }
}
