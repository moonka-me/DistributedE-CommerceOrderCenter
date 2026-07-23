package com.alibaba.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class PaymentCallbackRequest {
    @NotBlank(message = "orderNo must not be blank")
    private String orderNo;

    @NotBlank(message = "paymentNo must not be blank")
    private String paymentNo;

    @NotNull(message = "paymentStatus must not be null")
    private Integer paymentStatus;

    @NotNull(message = "paymentAmount must not be null")
    private BigDecimal paymentAmount;

    @NotBlank(message = "sign must not be blank")
    private String sign;
}
