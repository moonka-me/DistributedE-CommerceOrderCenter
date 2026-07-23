package com.alibaba.order.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class CreateOrderRequest {
    @NotNull(message = "userId must not be null")
    private Long userId;

    @NotBlank(message = "channel must not be blank")
    private String channel = "DEFAULT";

    @NotNull(message = "productId must not be null")
    private Long productId;

    private String productName;

    @NotNull(message = "quantity must not be null")
    @Min(value = 1, message = "quantity must be greater than 0")
    private Integer quantity;

    @NotNull(message = "totalAmount must not be null")
    @DecimalMin(value = "0.01", message = "totalAmount must be greater than 0")
    private BigDecimal totalAmount;

    private String address;
    private String remark;

    @NotBlank(message = "requestId must not be blank")
    private String requestId;
}
