package com.alibaba.coupon.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class CouponCommandRequest {
    @NotNull
    @Positive
    private Long tenantId;

    @NotNull
    @Positive
    private Long userId;

    @NotNull
    @Positive
    private Long couponId;

    @NotBlank
    private String orderNo;

    @NotBlank
    private String requestId;
}
