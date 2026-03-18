package com.alibaba.payment.service;

import com.alibaba.payment.dto.PaymentCallbackRequest;

public interface PaymentService {
    /**
     * 处理支付回调（幂等性设计）
     */
    void handlePaymentCallback(PaymentCallbackRequest request);
}
