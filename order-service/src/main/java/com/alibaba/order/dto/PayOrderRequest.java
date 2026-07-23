package com.alibaba.order.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class PayOrderRequest {
    @NotBlank(message = "paymentNo must not be blank")
    private String paymentNo;

    @NotBlank(message = "requestId must not be blank")
    private String requestId;
}
