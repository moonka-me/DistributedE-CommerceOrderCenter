package com.alibaba.payment.controller;

import com.alibaba.order.common.result.Result;
import com.alibaba.payment.dto.PaymentCallbackRequest;
import com.alibaba.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 支付控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/payment")
@RequiredArgsConstructor
public class PaymentController {
    
    private final PaymentService paymentService;

    /**
     * 支付回调接口（幂等性设计）
     */
    @PostMapping("/callback")
    public Result<Void> paymentCallback(@RequestBody PaymentCallbackRequest request) {
        log.info("收到支付回调: orderNo={}, paymentNo={}", 
            request.getOrderNo(), request.getPaymentNo());
        
        paymentService.handlePaymentCallback(request);
        return Result.success();
    }
}
