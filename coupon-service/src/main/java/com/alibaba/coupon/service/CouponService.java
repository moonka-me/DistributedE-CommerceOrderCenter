package com.alibaba.coupon.service;

import com.alibaba.coupon.dto.CouponCommandRequest;
import com.alibaba.coupon.dto.CouponLockRequest;

public interface CouponService {
    void lock(CouponLockRequest request);

    void consume(CouponCommandRequest request);

    void release(CouponCommandRequest request);

    void expireLock(Long lockId);

    default void lockCoupon(CouponLockRequest request) {
        lock(request);
    }

    default void consumeCoupon(CouponCommandRequest request) {
        consume(request);
    }

    default void releaseCoupon(CouponCommandRequest request) {
        release(request);
    }
}
