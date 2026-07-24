package com.alibaba.coupon.controller;

import com.alibaba.coupon.dto.CouponCommandRequest;
import com.alibaba.coupon.dto.CouponLockRequest;
import com.alibaba.coupon.service.CouponService;
import com.alibaba.order.common.result.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/coupon")
@RequiredArgsConstructor
public class CouponController {
    private final CouponService couponService;

    @PostMapping("/lock")
    public Result<Void> lock(@Valid @RequestBody CouponLockRequest request) {
        couponService.lock(request);
        return Result.success();
    }

    @PostMapping("/consume")
    public Result<Void> consume(@Valid @RequestBody CouponCommandRequest request) {
        couponService.consume(request);
        return Result.success();
    }

    @PostMapping("/release")
    public Result<Void> release(@Valid @RequestBody CouponCommandRequest request) {
        couponService.release(request);
        return Result.success();
    }
}
