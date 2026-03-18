package com.alibaba.payment.dto;

import lombok.Data;

/**
 * 支付回调请求
 */
@Data
public class PaymentCallbackRequest {
    private String orderNo;
    private String paymentNo;
    private Integer paymentStatus; // 1-成功，0-失败
    private Long paymentAmount;
    private String sign;
}
