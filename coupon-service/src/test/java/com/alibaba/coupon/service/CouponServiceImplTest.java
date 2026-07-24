package com.alibaba.coupon.service;

import com.alibaba.coupon.entity.CouponLock;
import com.alibaba.coupon.entity.UserCoupon;
import com.alibaba.coupon.job.CouponLockExpiryJob;
import com.alibaba.coupon.mapper.CouponLockMapper;
import com.alibaba.coupon.mapper.UserCouponMapper;
import com.alibaba.coupon.service.impl.CouponServiceImpl;
import com.alibaba.coupon.dto.CouponCommandRequest;
import com.alibaba.coupon.dto.CouponLockRequest;
import com.alibaba.order.common.context.DataPermissionContext;
import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.exception.IdempotencyConflictException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CouponServiceImplTest {
    private final UserCouponMapper userCouponMapper = mock(UserCouponMapper.class);
    private final CouponLockMapper couponLockMapper = mock(CouponLockMapper.class);

    private CouponService couponService;

    @BeforeEach
    void setUp() {
        DataPermissionContext.set(DataPermissionContext.Scope.user(7L, 10L));
        couponService = new CouponServiceImpl(userCouponMapper, couponLockMapper);
    }

    @AfterEach
    void tearDown() {
        DataPermissionContext.clear();
    }

    @Test
    void shouldLockAvailableCouponAndCreateOrderLock() {
        UserCoupon coupon = userCoupon(UserCoupon.State.AVAILABLE);
        when(userCouponMapper.selectByTenantUserCoupon(7L, 10L, 2001L)).thenReturn(coupon);
        when(couponLockMapper.selectByOrderCoupon(7L, "ORD-1", 2001L)).thenReturn(null);
        when(couponLockMapper.insert(any(CouponLock.class))).thenReturn(1);
        stubUserCouponTransition(coupon);

        couponService.lock(lockRequest("ORD-1", "REQ-1"));

        var lock = org.mockito.ArgumentCaptor.forClass(CouponLock.class);
        verify(couponLockMapper).insert(lock.capture());
        assertEquals(CouponLock.State.LOCKED, lock.getValue().getState());
        assertEquals(lockRequest("ORD-1", "REQ-1").canonicalHash(), lock.getValue().getRequestHash());
        assertNotNull(lock.getValue().getExpireTime());
        verify(userCouponMapper).transition(
            eq(coupon.getUserCouponId()), eq(UserCoupon.State.AVAILABLE), eq(0),
            eq(UserCoupon.State.LOCKED), any(LocalDateTime.class));
    }

    @Test
    void shouldAcceptMatchingDuplicateLockWithoutChangingCoupon() {
        CouponLock lock = couponLock(CouponLock.State.LOCKED, "ORD-1", "REQ-1");
        UserCoupon coupon = userCoupon(UserCoupon.State.LOCKED);
        when(couponLockMapper.selectByOrderCoupon(7L, "ORD-1", 2001L)).thenReturn(lock);
        when(userCouponMapper.selectByTenantUserCoupon(7L, 10L, 2001L)).thenReturn(coupon);

        couponService.lock(lockRequest("ORD-1", "REQ-2"));

        verify(couponLockMapper, never()).insert(any(CouponLock.class));
        verify(userCouponMapper, never()).transition(any(Long.class), any(UserCoupon.State.class),
            anyInt(), any(UserCoupon.State.class), any(LocalDateTime.class));
    }

    @Test
    void shouldRejectDuplicateLockWhoseLeaseAlreadyExpired() {
        CouponLock lock = couponLock(CouponLock.State.LOCKED, "ORD-1", "REQ-1");
        lock.setExpireTime(LocalDateTime.now().minusSeconds(1));
        when(couponLockMapper.selectByOrderCoupon(7L, "ORD-1", 2001L)).thenReturn(lock);
        when(userCouponMapper.selectByTenantUserCoupon(7L, 10L, 2001L))
            .thenReturn(userCoupon(UserCoupon.State.LOCKED));

        assertThrows(IdempotencyConflictException.class,
            () -> couponService.lock(lockRequest("ORD-1", "REQ-2")));
    }

    @Test
    void shouldRejectDifferentOrderTryingLockedCoupon() {
        UserCoupon coupon = userCoupon(UserCoupon.State.LOCKED);
        when(couponLockMapper.selectByOrderCoupon(7L, "ORD-2", 2001L)).thenReturn(null);
        when(userCouponMapper.selectByTenantUserCoupon(7L, 10L, 2001L)).thenReturn(coupon);

        assertThrows(IdempotencyConflictException.class,
            () -> couponService.lock(lockRequest("ORD-2", "REQ-2")));
        verify(couponLockMapper, never()).insert(any(CouponLock.class));
    }

    @Test
    void shouldConsumeOnceAndAcceptDuplicateConsume() {
        CouponLock lock = couponLock(CouponLock.State.LOCKED, "ORD-1", "REQ-1");
        UserCoupon coupon = userCoupon(UserCoupon.State.LOCKED);
        configureCommand(lock, coupon);
        when(couponLockMapper.transition(eq(1L), eq(CouponLock.State.LOCKED), eq(0),
            eq(CouponLock.State.USED), any(LocalDateTime.class))).thenAnswer(invocation -> {
                lock.setState(CouponLock.State.USED);
                lock.setVersion(1);
                return 1;
            });
        when(userCouponMapper.transition(eq(1L), eq(UserCoupon.State.LOCKED), eq(0),
            eq(UserCoupon.State.USED), any(LocalDateTime.class))).thenAnswer(invocation -> {
                coupon.setState(UserCoupon.State.USED);
                coupon.setVersion(1);
                return 1;
            });

        couponService.consume(command("ORD-1", "REQ-C-1"));
        couponService.consume(command("ORD-1", "REQ-C-2"));

        verify(couponLockMapper, times(1)).transition(eq(1L), eq(CouponLock.State.LOCKED), eq(0),
            eq(CouponLock.State.USED), any(LocalDateTime.class));
        verify(userCouponMapper, times(1)).transition(eq(1L), eq(UserCoupon.State.LOCKED), eq(0),
            eq(UserCoupon.State.USED), any(LocalDateTime.class));
    }

    @Test
    void shouldReleaseOnceAndAcceptDuplicateRelease() {
        CouponLock lock = couponLock(CouponLock.State.LOCKED, "ORD-1", "REQ-1");
        UserCoupon coupon = userCoupon(UserCoupon.State.LOCKED);
        configureCommand(lock, coupon);
        when(couponLockMapper.transition(eq(1L), eq(CouponLock.State.LOCKED), eq(0),
            eq(CouponLock.State.RELEASED), any(LocalDateTime.class))).thenAnswer(invocation -> {
                lock.setState(CouponLock.State.RELEASED);
                lock.setVersion(1);
                return 1;
            });
        when(userCouponMapper.transition(eq(1L), eq(UserCoupon.State.LOCKED), eq(0),
            eq(UserCoupon.State.AVAILABLE), any(LocalDateTime.class))).thenAnswer(invocation -> {
                coupon.setState(UserCoupon.State.AVAILABLE);
                coupon.setVersion(1);
                return 1;
            });

        couponService.release(command("ORD-1", "REQ-R-1"));
        couponService.release(command("ORD-1", "REQ-R-2"));

        verify(couponLockMapper, times(1)).transition(eq(1L), eq(CouponLock.State.LOCKED), eq(0),
            eq(CouponLock.State.RELEASED), any(LocalDateTime.class));
        verify(userCouponMapper, times(1)).transition(eq(1L), eq(UserCoupon.State.LOCKED), eq(0),
            eq(UserCoupon.State.AVAILABLE), any(LocalDateTime.class));
    }

    @Test
    void shouldRejectConflictingCommandStateOrUser() {
        CouponLock lock = couponLock(CouponLock.State.RELEASED, "ORD-1", "REQ-1");
        UserCoupon coupon = userCoupon(UserCoupon.State.AVAILABLE);
        configureCommand(lock, coupon);

        assertThrows(IdempotencyConflictException.class,
            () -> couponService.consume(command("ORD-1", "REQ-C-1")));
    }

    @Test
    void shouldRejectConsumeAfterLockExpiry() {
        CouponLock lock = couponLock(CouponLock.State.LOCKED, "ORD-1", "REQ-1");
        lock.setExpireTime(LocalDateTime.now().minusSeconds(1));
        UserCoupon coupon = userCoupon(UserCoupon.State.LOCKED);
        configureCommand(lock, coupon);

        assertThrows(IdempotencyConflictException.class,
            () -> couponService.consume(command("ORD-1", "REQ-C-1")));
        verify(couponLockMapper, never()).transition(any(Long.class), any(CouponLock.State.class),
            anyInt(), any(CouponLock.State.class), any(LocalDateTime.class));
    }

    @Test
    void shouldAcquireCouponRowBeforeOrderLockRow() {
        List<String> acquisitionOrder = new ArrayList<>();
        UserCoupon coupon = userCoupon(UserCoupon.State.USED);
        CouponLock lock = couponLock(CouponLock.State.USED, "ORD-1", "REQ-1");
        when(userCouponMapper.selectByTenantUserCoupon(7L, 10L, 2001L)).thenAnswer(invocation -> {
            acquisitionOrder.add("coupon");
            return coupon;
        });
        when(couponLockMapper.selectByOrderCoupon(7L, "ORD-1", 2001L)).thenAnswer(invocation -> {
            acquisitionOrder.add("lock");
            return lock;
        });

        couponService.consume(command("ORD-1", "REQ-C-1"));

        assertEquals(List.of("coupon", "lock"), acquisitionOrder);
    }

    @Test
    void shouldRejectBodyIdentityThatDoesNotMatchTrustedScope() {
        CouponLockRequest request = lockRequest("ORD-1", "REQ-1");
        request.setUserId(11L);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> couponService.lock(request));

        assertEquals(403, exception.getCode());
        verify(userCouponMapper, never()).selectByTenantUserCoupon(any(), any(), any());
    }

    @Test
    void shouldExpireOnlyLockedCouponAndRestoreAvailability() {
        CouponLock lock = couponLock(CouponLock.State.LOCKED, "ORD-1", "REQ-1");
        lock.setExpireTime(LocalDateTime.now().minusMinutes(1));
        UserCoupon coupon = userCoupon(UserCoupon.State.LOCKED);
        when(couponLockMapper.selectById(1L)).thenReturn(lock);
        when(couponLockMapper.selectByOrderCoupon(7L, "ORD-1", 2001L)).thenReturn(lock);
        when(userCouponMapper.selectByTenantUserCoupon(7L, 10L, 2001L)).thenReturn(coupon);
        when(couponLockMapper.transition(eq(1L), eq(CouponLock.State.LOCKED), eq(0),
            eq(CouponLock.State.EXPIRED), any(LocalDateTime.class))).thenAnswer(invocation -> {
                lock.setState(CouponLock.State.EXPIRED);
                lock.setVersion(1);
                return 1;
            });
        when(userCouponMapper.transition(eq(1L), eq(UserCoupon.State.LOCKED), eq(0),
            eq(UserCoupon.State.AVAILABLE), any(LocalDateTime.class))).thenAnswer(invocation -> {
                coupon.setState(UserCoupon.State.AVAILABLE);
                coupon.setVersion(1);
                return 1;
            });

        couponService.expireLock(1L);
        couponService.expireLock(1L);

        verify(couponLockMapper, times(1)).transition(eq(1L), eq(CouponLock.State.LOCKED), eq(0),
            eq(CouponLock.State.EXPIRED), any(LocalDateTime.class));
        verify(userCouponMapper, times(1)).transition(eq(1L), eq(UserCoupon.State.LOCKED), eq(0),
            eq(UserCoupon.State.AVAILABLE), any(LocalDateTime.class));
    }

    @Test
    void shouldExpireCandidatesThroughIndependentServiceCalls() {
        CouponService service = mock(CouponService.class);
        CouponLock first = couponLock(CouponLock.State.LOCKED, "ORD-1", "REQ-1");
        CouponLock second = couponLock(CouponLock.State.LOCKED, "ORD-2", "REQ-2");
        second.setLockId(2L);
        DataPermissionContext.Scope previous = DataPermissionContext.get();
        when(couponLockMapper.selectExpiredLocked(any(LocalDateTime.class), eq(10)))
            .thenAnswer(invocation -> {
                assertTrue(DataPermissionContext.require().isSystemScope());
                return List.of(first, second);
            });
        org.mockito.Mockito.doAnswer(invocation -> {
            assertTrue(DataPermissionContext.require().isSystemScope());
            return null;
        }).when(service).expireLock(any(Long.class));
        CouponLockExpiryJob job = new CouponLockExpiryJob(couponLockMapper, service);

        assertEquals(2, job.runOnce(10));
        verify(service).expireLock(1L);
        verify(service).expireLock(2L);
        assertSame(previous, DataPermissionContext.get());
    }

    private void configureCommand(CouponLock lock, UserCoupon coupon) {
        when(couponLockMapper.selectByOrderCoupon(7L, "ORD-1", 2001L)).thenReturn(lock);
        when(userCouponMapper.selectByTenantUserCoupon(7L, 10L, 2001L)).thenReturn(coupon);
    }

    private void stubUserCouponTransition(UserCoupon coupon) {
        when(userCouponMapper.transition(eq(coupon.getUserCouponId()), any(UserCoupon.State.class),
            anyInt(), any(UserCoupon.State.class), any(LocalDateTime.class))).thenAnswer(invocation -> {
                UserCoupon.State next = invocation.getArgument(3);
                coupon.setState(next);
                coupon.setVersion(coupon.getVersion() + 1);
                return 1;
            });
    }

    private static CouponLockRequest lockRequest(String orderNo, String requestId) {
        CouponLockRequest request = new CouponLockRequest();
        request.setTenantId(7L);
        request.setUserId(10L);
        request.setCouponId(2001L);
        request.setOrderNo(orderNo);
        request.setRequestId(requestId);
        return request;
    }

    private static CouponCommandRequest command(String orderNo, String requestId) {
        CouponCommandRequest request = new CouponCommandRequest();
        request.setTenantId(7L);
        request.setUserId(10L);
        request.setCouponId(2001L);
        request.setOrderNo(orderNo);
        request.setRequestId(requestId);
        return request;
    }

    private static UserCoupon userCoupon(UserCoupon.State state) {
        UserCoupon coupon = new UserCoupon();
        coupon.setUserCouponId(1L);
        coupon.setTenantId(7L);
        coupon.setUserId(10L);
        coupon.setCouponId(2001L);
        coupon.setState(state);
        coupon.setVersion(0);
        return coupon;
    }

    private static CouponLock couponLock(CouponLock.State state, String orderNo, String requestId) {
        CouponLock lock = new CouponLock();
        lock.setLockId(1L);
        lock.setTenantId(7L);
        lock.setUserId(10L);
        lock.setCouponId(2001L);
        lock.setOrderNo(orderNo);
        lock.setRequestId(requestId);
        lock.setRequestHash(lockRequest(orderNo, requestId).canonicalHash());
        lock.setExpireTime(LocalDateTime.now().plusMinutes(30));
        lock.setState(state);
        lock.setVersion(0);
        return lock;
    }
}
