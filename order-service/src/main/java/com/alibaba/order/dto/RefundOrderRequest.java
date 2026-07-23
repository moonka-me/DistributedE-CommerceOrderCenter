package com.alibaba.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class RefundOrderRequest {
    @NotBlank(message = "refundNo must not be blank")
    private String refundNo;

    @NotNull(message = "refundAmount must not be null")
    private BigDecimal refundAmount;

    @NotBlank(message = "requestId must not be blank")
    private String requestId;

    private String reason;
}
