package com.alibaba.coupon.job;

import com.alibaba.coupon.entity.CouponLock;
import com.alibaba.coupon.mapper.CouponLockMapper;
import com.alibaba.coupon.service.CouponService;
import com.alibaba.order.common.context.DataPermissionContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class CouponLockExpiryJob {
    private final CouponLockMapper couponLockMapper;
    private final CouponService couponService;

    @Scheduled(fixedDelayString = "${coupon.lock.expiry.fixed-delay-ms:60000}")
    public void runScheduled() {
        runOnce(100);
    }

    public int runOnce(int limit) {
        if (limit <= 0) {
            return 0;
        }
        DataPermissionContext.Scope previous = DataPermissionContext.get();
        DataPermissionContext.set(DataPermissionContext.Scope.system("coupon-lock-expiry"));
        try {
            List<CouponLock> locks = couponLockMapper.selectExpiredLocked(LocalDateTime.now(), limit);
            int processed = 0;
            for (CouponLock lock : locks) {
                try {
                    couponService.expireLock(lock.getLockId());
                    processed++;
                } catch (RuntimeException exception) {
                    log.warn("Failed to expire coupon lock {}", lock.getLockId(), exception);
                }
            }
            return processed;
        } finally {
            if (previous == null) {
                DataPermissionContext.clear();
            } else {
                DataPermissionContext.set(previous);
            }
        }
    }
}
