package com.alibaba.order.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class CreateOrderItemRequest {
    @NotNull(message = "productId must not be null")
    private Long productId;

    @NotBlank(message = "productName must not be blank")
    private String productName;

    @NotNull(message = "quantity must not be null")
    @Positive(message = "quantity must be greater than 0")
    private Integer quantity;

    @NotNull(message = "salePrice must not be null")
    @DecimalMin(value = "0.00", message = "salePrice must not be negative")
    private BigDecimal salePrice;
}
