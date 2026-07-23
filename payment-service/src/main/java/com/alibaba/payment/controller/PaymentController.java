package com.alibaba.payment.controller;

import com.alibaba.order.common.result.Result;
import com.alibaba.payment.dto.PaymentCallbackRequest;
import com.alibaba.payment.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/payment")
@RequiredArgsConstructor
public class PaymentController {
    private final PaymentService paymentService;

    @PostMapping("/callback")
    public Result<Void> paymentCallback(@Valid @RequestBody PaymentCallbackRequest request) {
        log.info("Payment callback received: orderNo={}, paymentNo={}", request.getOrderNo(), request.getPaymentNo());
        paymentService.handlePaymentCallback(request);
        return Result.success();
    }
}
