package com.alibaba.order.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class PayOrderRequest {
    @NotBlank(message = "paymentNo must not be blank")
    private String paymentNo;

    @NotNull(message = "paymentAmount must not be null")
    @DecimalMin(value = "0.01", message = "paymentAmount must be greater than 0")
    private BigDecimal paymentAmount;

    @NotBlank(message = "requestId must not be blank")
    private String requestId;
}
