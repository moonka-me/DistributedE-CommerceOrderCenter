package com.alibaba.coupon.service.impl;

import com.alibaba.coupon.dto.CouponCommandRequest;
import com.alibaba.coupon.dto.CouponLockRequest;
import com.alibaba.coupon.entity.CouponLock;
import com.alibaba.coupon.entity.UserCoupon;
import com.alibaba.coupon.mapper.CouponLockMapper;
import com.alibaba.coupon.mapper.UserCouponMapper;
import com.alibaba.coupon.service.CouponService;
import com.alibaba.order.common.context.DataPermissionContext;
import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.exception.IdempotencyConflictException;
import com.alibaba.order.common.result.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CouponServiceImpl implements CouponService {
    private static final Duration LOCK_TTL = Duration.ofMinutes(30);

    private final UserCouponMapper userCouponMapper;
    private final CouponLockMapper couponLockMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void lock(CouponLockRequest request) {
        validate(request);
        UserCoupon coupon = userCouponMapper.selectByTenantUserCoupon(
            request.getTenantId(), request.getUserId(), request.getCouponId());
        if (coupon == null) {
            throw new IdempotencyConflictException("Coupon is not owned by the requested user");
        }

        CouponLock existing = couponLockMapper.selectByOrderCoupon(
            request.getTenantId(), request.getOrderNo(), request.getCouponId());
        if (existing != null) {
            validateMatchingLock(existing, request);
            return;
        }
        validateAvailable(coupon);

        LocalDateTime now = LocalDateTime.now();
        CouponLock lock = new CouponLock();
        lock.setTenantId(request.getTenantId());
        lock.setCouponId(request.getCouponId());
        lock.setUserId(request.getUserId());
        lock.setOrderNo(request.getOrderNo());
        lock.setRequestId(request.getRequestId());
        lock.setRequestHash(request.canonicalHash());
        lock.setExpireTime(lockExpiry(coupon, now));
        lock.setState(CouponLock.State.LOCKED);
        lock.setVersion(0);
        lock.setCreateUserId(request.getUserId());
        lock.setUpdateUserId(request.getUserId());
        lock.setCreateTime(now);
        lock.setUpdateTime(now);
        lock.setDeleted(0);

        try {
            if (couponLockMapper.insert(lock) != 1) {
                throw new BusinessException("Failed to persist coupon lock");
            }
        } catch (DuplicateKeyException exception) {
            CouponLock winner = couponLockMapper.selectByOrderCoupon(
                request.getTenantId(), request.getOrderNo(), request.getCouponId());
            if (winner == null) {
                throw exception;
            }
            validateMatchingLock(winner, request);
            return;
        }

        int transitioned = userCouponMapper.transition(
            coupon.getUserCouponId(), UserCoupon.State.AVAILABLE, coupon.getVersion(),
            UserCoupon.State.LOCKED, now);
        if (transitioned == 0) {
            throw new IdempotencyConflictException("Coupon was locked by another order");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void consume(CouponCommandRequest request) {
        applyCommand(request, CouponLock.State.USED, UserCoupon.State.USED, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void release(CouponCommandRequest request) {
        applyCommand(request, CouponLock.State.RELEASED, UserCoupon.State.AVAILABLE, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void expireLock(Long lockId) {
        if (lockId == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "lockId must not be null");
        }
        CouponLock snapshot = couponLockMapper.selectById(lockId);
        LocalDateTime now = LocalDateTime.now();
        if (snapshot == null
            || snapshot.getState() != CouponLock.State.LOCKED
            || snapshot.getExpireTime() == null
            || snapshot.getExpireTime().isAfter(now)) {
            return;
        }

        UserCoupon coupon = userCouponMapper.selectByTenantUserCoupon(
            snapshot.getTenantId(), snapshot.getUserId(), snapshot.getCouponId());
        if (coupon == null) {
            throw new IdempotencyConflictException("Coupon for expired lock does not exist");
        }
        CouponLock lock = couponLockMapper.selectByOrderCoupon(
            snapshot.getTenantId(), snapshot.getOrderNo(), snapshot.getCouponId());
        if (lock == null || !Objects.equals(lock.getLockId(), lockId)
            || lock.getState() != CouponLock.State.LOCKED
            || lock.getExpireTime() == null
            || lock.getExpireTime().isAfter(now)) {
            return;
        }
        int lockTransitioned = couponLockMapper.transition(
            lock.getLockId(), CouponLock.State.LOCKED, lock.getVersion(),
            CouponLock.State.EXPIRED, now);
        if (lockTransitioned == 0) {
            return;
        }
        if (coupon.getState() == UserCoupon.State.AVAILABLE) {
            return;
        }
        if (coupon.getState() != UserCoupon.State.LOCKED
            || userCouponMapper.transition(coupon.getUserCouponId(), UserCoupon.State.LOCKED,
                coupon.getVersion(), UserCoupon.State.AVAILABLE, now) == 0) {
            throw new IdempotencyConflictException("Coupon state changed while expiring its lock");
        }
    }

    private void applyCommand(CouponCommandRequest request,
                              CouponLock.State targetLockState,
                              UserCoupon.State targetCouponState,
                              boolean requireActiveLease) {
        validate(request);
        UserCoupon coupon = userCouponMapper.selectByTenantUserCoupon(
            request.getTenantId(), request.getUserId(), request.getCouponId());
        if (coupon == null) {
            throw new IdempotencyConflictException("Coupon is not owned by the requested user");
        }
        CouponLock lock = couponLockMapper.selectByOrderCoupon(
            request.getTenantId(), request.getOrderNo(), request.getCouponId());
        if (lock == null) {
            throw new IdempotencyConflictException("Coupon lock does not exist for order "
                + request.getOrderNo());
        }
        validateLockIdentity(lock, request);
        if (lock.getState() == targetLockState) {
            return;
        }
        if (lock.getState() != CouponLock.State.LOCKED) {
            throw new IdempotencyConflictException(
                "Coupon lock cannot transition from " + lock.getState()
                    + " to " + targetLockState);
        }
        if (requireActiveLease) {
            validateActiveLock(lock);
        }
        if (coupon.getState() != UserCoupon.State.LOCKED) {
            throw new IdempotencyConflictException("Coupon is not locked by this order");
        }

        LocalDateTime now = LocalDateTime.now();
        int lockTransitioned = couponLockMapper.transition(
            lock.getLockId(), CouponLock.State.LOCKED, lock.getVersion(), targetLockState, now);
        if (lockTransitioned == 0) {
            CouponLock latest = couponLockMapper.selectByOrderCoupon(
                request.getTenantId(), request.getOrderNo(), request.getCouponId());
            if (latest != null && latest.getState() == targetLockState) {
                return;
            }
            throw new IdempotencyConflictException("Coupon lock changed concurrently");
        }
        int couponTransitioned = userCouponMapper.transition(
            coupon.getUserCouponId(), UserCoupon.State.LOCKED, coupon.getVersion(),
            targetCouponState, now);
        if (couponTransitioned == 0) {
            throw new IdempotencyConflictException("Coupon state changed concurrently");
        }
    }

    private void validateMatchingLock(CouponLock lock, CouponLockRequest request) {
        validateLockIdentity(lock, request.getTenantId(), request.getUserId(),
            request.getCouponId(), request.getOrderNo());
        if (!Objects.equals(lock.getRequestHash(), request.canonicalHash())
            || lock.getState() != CouponLock.State.LOCKED) {
            throw new IdempotencyConflictException(
                "Order already has a different coupon lock command");
        }
        validateActiveLock(lock);
    }

    private void validateLockIdentity(CouponLock lock, CouponCommandRequest request) {
        validateLockIdentity(lock, request.getTenantId(), request.getUserId(),
            request.getCouponId(), request.getOrderNo());
    }

    private void validateLockIdentity(CouponLock lock, Long tenantId, Long userId,
                                      Long couponId, String orderNo) {
        if (!Objects.equals(lock.getTenantId(), tenantId)
            || !Objects.equals(lock.getUserId(), userId)
            || !Objects.equals(lock.getCouponId(), couponId)
            || !Objects.equals(lock.getOrderNo(), orderNo)) {
            throw new IdempotencyConflictException("Coupon lock identity conflicts with command");
        }
    }

    private void validateAvailable(UserCoupon coupon) {
        LocalDateTime now = LocalDateTime.now();
        if (coupon.getState() != UserCoupon.State.AVAILABLE
            || coupon.getValidFrom() != null && coupon.getValidFrom().isAfter(now)
            || coupon.getValidUntil() != null && !coupon.getValidUntil().isAfter(now)) {
            throw new IdempotencyConflictException("Coupon is not available");
        }
    }

    private void validateActiveLock(CouponLock lock) {
        if (lock.getExpireTime() == null || !lock.getExpireTime().isAfter(LocalDateTime.now())) {
            throw new IdempotencyConflictException("Coupon lock has expired");
        }
    }

    private LocalDateTime lockExpiry(UserCoupon coupon, LocalDateTime now) {
        LocalDateTime expiry = now.plus(LOCK_TTL);
        if (coupon.getValidUntil() != null && coupon.getValidUntil().isBefore(expiry)) {
            return coupon.getValidUntil();
        }
        return expiry;
    }

    private void validate(CouponLockRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "request must not be null");
        }
        validateIdentity(request.getTenantId(), request.getUserId(), request.getCouponId(),
            request.getOrderNo(), request.getRequestId());
    }

    private void validate(CouponCommandRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "request must not be null");
        }
        validateIdentity(request.getTenantId(), request.getUserId(), request.getCouponId(),
            request.getOrderNo(), request.getRequestId());
    }

    private void validateIdentity(Long tenantId, Long userId, Long couponId,
                                  String orderNo, String requestId) {
        if (tenantId == null || tenantId <= 0
            || userId == null || userId <= 0
            || couponId == null || couponId <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                "tenantId, userId and couponId must be greater than 0");
        }
        if (orderNo == null || orderNo.isBlank() || requestId == null || requestId.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                "orderNo and requestId must not be blank");
        }
        DataPermissionContext.Scope scope = DataPermissionContext.require();
        if (!scope.isSystemScope()
            && (!Objects.equals(scope.getTenantId(), tenantId)
                || !Objects.equals(scope.getUserId(), userId))) {
            throw new BusinessException(ErrorCode.FORBIDDEN,
                "Coupon command identity does not match trusted scope");
        }
    }
}
