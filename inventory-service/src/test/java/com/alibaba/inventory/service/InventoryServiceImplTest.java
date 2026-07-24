package com.alibaba.inventory.service;

import com.alibaba.inventory.dto.InventoryReserveRequest;
import com.alibaba.inventory.dto.ResourceCommandRequest;
import com.alibaba.inventory.entity.InventoryReservation;
import com.alibaba.inventory.job.InventoryReservationExpiryJob;
import com.alibaba.inventory.mapper.InventoryMapper;
import com.alibaba.inventory.mapper.InventoryReservationMapper;
import com.alibaba.inventory.service.impl.InventoryServiceImpl;
import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.exception.IdempotencyConflictException;
import com.alibaba.order.common.util.RedisDistributedLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InventoryServiceImplTest {
    private final InventoryMapper inventoryMapper = mock(InventoryMapper.class);
    private final InventoryReservationMapper reservationMapper = mock(InventoryReservationMapper.class);
    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    private final RedisDistributedLock distributedLock = mock(RedisDistributedLock.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valueOperations = mock(ValueOperations.class);

    private InventoryService inventoryService;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(distributedLock.lock(anyString(), anyLong())).thenReturn("lock-value");
        inventoryService = new InventoryServiceImpl(
            inventoryMapper,
            reservationMapper,
            redisTemplate,
            distributedLock
        );
    }

    @Test
    void shouldPreDeductStockWhenCacheAndDbAllow() {
        when(valueOperations.get("inventory:1001")).thenReturn("10");
        when(inventoryMapper.deductStock(1001L, 2)).thenReturn(1);

        assertTrue(inventoryService.tryDeductStock(1001L, 2));

        verify(inventoryMapper).deductStock(1001L, 2);
        verify(distributedLock).unlock("inventory_lock:1001", "lock-value");
    }

    @Test
    void shouldRejectWhenCacheStockInsufficient() {
        when(valueOperations.get("inventory:1001")).thenReturn("1");

        assertFalse(inventoryService.tryDeductStock(1001L, 2));

        verify(inventoryMapper, never()).deductStock(1001L, 2);
        verify(distributedLock).unlock("inventory_lock:1001", "lock-value");
    }

    @Test
    void shouldThrowWhenLockUnavailable() {
        when(distributedLock.lock(anyString(), anyLong())).thenReturn(null);

        assertThrows(BusinessException.class, () -> inventoryService.tryDeductStock(1001L, 1));
        verify(inventoryMapper, never()).deductStock(eq(1001L), eq(1));
    }

    @Test
    void shouldConfirmAndRollbackLegacyStock() {
        when(inventoryMapper.confirmDeductStock(1001L, 2)).thenReturn(1);
        when(inventoryMapper.rollbackStock(1001L, 2)).thenReturn(1);

        assertTrue(inventoryService.confirmDeductStock(1001L, 2));
        assertTrue(inventoryService.cancelDeductStock(1001L, 2));
    }

    @Test
    void shouldValidateLegacyQuantity() {
        assertThrows(BusinessException.class, () -> inventoryService.tryDeductStock(1001L, 0));
        assertThrows(BusinessException.class, () -> inventoryService.confirmDeductStock(1001L, -1));
        assertThrows(BusinessException.class, () -> inventoryService.cancelDeductStock(null, 1));
    }

    @Test
    void shouldReserveOnceAndAcceptMatchingDuplicate() {
        InventoryReserveRequest request = reserveRequest(2);
        when(reservationMapper.selectByOrderProduct(7L, "ORD-1", 1001L)).thenReturn(null);
        when(reservationMapper.insert(any(InventoryReservation.class))).thenReturn(1);
        when(inventoryMapper.reserveStock(1001L, 2)).thenReturn(1);

        inventoryService.reserve(request);

        var reservation = org.mockito.ArgumentCaptor.forClass(InventoryReservation.class);
        verify(reservationMapper).insert(reservation.capture());
        assertEquals(InventoryReservation.State.RESERVED, reservation.getValue().getState());
        assertEquals(request.canonicalHash(), reservation.getValue().getRequestHash());
        assertNotNull(reservation.getValue().getExpireTime());
        verify(inventoryMapper).reserveStock(1001L, 2);

        when(reservationMapper.selectByOrderProduct(7L, "ORD-1", 1001L))
            .thenReturn(reservation.getValue());
        inventoryService.reserve(request);

        verify(reservationMapper, times(1)).insert(any(InventoryReservation.class));
        verify(inventoryMapper, times(1)).reserveStock(1001L, 2);
    }

    @Test
    void shouldRejectDuplicateReserveWithChangedQuantity() {
        InventoryReserveRequest original = reserveRequest(2);
        InventoryReservation existing = reservation(
            InventoryReservation.State.RESERVED,
            2,
            original.canonicalHash()
        );
        when(reservationMapper.selectByOrderProduct(7L, "ORD-1", 1001L)).thenReturn(existing);

        assertThrows(IdempotencyConflictException.class,
            () -> inventoryService.reserve(reserveRequest(3)));
        verify(inventoryMapper, never()).reserveStock(anyLong(), anyInt());
    }

    @Test
    void shouldConfirmOnceAndAcceptDuplicateConfirm() {
        InventoryReservation reservation = reservation(InventoryReservation.State.RESERVED, 2, "hash");
        configureCurrentReservation(reservation);
        when(inventoryMapper.confirmStock(1001L, 2)).thenReturn(1);

        inventoryService.confirm(command(2));
        inventoryService.confirm(command(2));

        assertEquals(InventoryReservation.State.CONFIRMED, reservation.getState());
        verify(inventoryMapper, times(1)).confirmStock(1001L, 2);
        verify(reservationMapper, times(1)).transition(
            eq(reservation.getReservationId()),
            eq(InventoryReservation.State.RESERVED),
            eq(0),
            eq(InventoryReservation.State.CONFIRMED),
            any(LocalDateTime.class)
        );
    }

    @Test
    void shouldReleaseReservedStockOnceAndAcceptDuplicateRelease() {
        InventoryReservation reservation = reservation(InventoryReservation.State.RESERVED, 2, "hash");
        configureCurrentReservation(reservation);
        when(inventoryMapper.releaseReservedStock(1001L, 2)).thenReturn(1);

        inventoryService.release(command(2));
        inventoryService.release(command(2));

        assertEquals(InventoryReservation.State.RELEASED, reservation.getState());
        verify(inventoryMapper, times(1)).releaseReservedStock(1001L, 2);
    }

    @Test
    void shouldRestockConfirmedStockOnceAndAcceptDuplicateRestock() {
        InventoryReservation reservation = reservation(InventoryReservation.State.CONFIRMED, 2, "hash");
        configureCurrentReservation(reservation);
        when(inventoryMapper.restockConfirmed(1001L, 2)).thenReturn(1);

        inventoryService.restock(command(2));
        inventoryService.restock(command(2));

        assertEquals(InventoryReservation.State.RESTOCKED, reservation.getState());
        verify(inventoryMapper, times(1)).restockConfirmed(1001L, 2);
    }

    @Test
    void shouldRejectChangedCommandAndInvalidStateTransition() {
        InventoryReservation reservation = reservation(InventoryReservation.State.CONFIRMED, 2, "hash");
        configureCurrentReservation(reservation);

        assertThrows(IdempotencyConflictException.class,
            () -> inventoryService.confirm(command(3)));
        assertThrows(IdempotencyConflictException.class,
            () -> inventoryService.release(command(2)));
    }

    @Test
    void shouldExpireOnlyReservedReservationOnce() {
        InventoryReservation reservation = reservation(InventoryReservation.State.RESERVED, 2, "hash");
        reservation.setExpireTime(LocalDateTime.now().minusMinutes(1));
        configureCurrentReservation(reservation);
        when(inventoryMapper.releaseReservedStock(1001L, 2)).thenReturn(1);

        inventoryService.expireReservation(reservation.getReservationId());
        inventoryService.expireReservation(reservation.getReservationId());

        assertEquals(InventoryReservation.State.EXPIRED, reservation.getState());
        verify(inventoryMapper, times(1)).releaseReservedStock(1001L, 2);
    }

    @Test
    void shouldProcessEachExpiredReservationThroughTransactionalServiceBoundary() {
        InventoryReservationMapper mapper = mock(InventoryReservationMapper.class);
        InventoryService service = mock(InventoryService.class);
        InventoryReservation first = reservation(InventoryReservation.State.RESERVED, 1, "hash-1");
        InventoryReservation second = reservation(InventoryReservation.State.RESERVED, 1, "hash-2");
        second.setReservationId(2L);
        when(mapper.selectExpiredReserved(any(LocalDateTime.class), eq(10)))
            .thenReturn(List.of(first, second));
        InventoryReservationExpiryJob job = new InventoryReservationExpiryJob(mapper, service);

        assertEquals(2, job.runOnce(10));
        verify(service).expireReservation(1L);
        verify(service).expireReservation(2L);
    }

    private void configureCurrentReservation(InventoryReservation reservation) {
        when(reservationMapper.selectByOrderProduct(7L, "ORD-1", 1001L)).thenReturn(reservation);
        when(reservationMapper.selectById(reservation.getReservationId())).thenReturn(reservation);
        when(reservationMapper.transition(
            eq(reservation.getReservationId()),
            any(InventoryReservation.State.class),
            anyInt(),
            any(InventoryReservation.State.class),
            any(LocalDateTime.class)
        )).thenAnswer(invocation -> {
            InventoryReservation.State expected = invocation.getArgument(1);
            Integer expectedVersion = invocation.getArgument(2);
            InventoryReservation.State next = invocation.getArgument(3);
            if (reservation.getState() != expected || !reservation.getVersion().equals(expectedVersion)) {
                return 0;
            }
            reservation.setState(next);
            reservation.setVersion(reservation.getVersion() + 1);
            return 1;
        });
    }

    private static InventoryReserveRequest reserveRequest(int quantity) {
        InventoryReserveRequest request = new InventoryReserveRequest();
        request.setTenantId(7L);
        request.setOrderNo("ORD-1");
        request.setRequestId("REQ-1");
        request.setItems(List.of(item(quantity)));
        return request;
    }

    private static ResourceCommandRequest command(int quantity) {
        ResourceCommandRequest request = new ResourceCommandRequest();
        request.setTenantId(7L);
        request.setOrderNo("ORD-1");
        request.setRequestId("REQ-CMD-1");
        request.setItems(List.of(item(quantity)));
        return request;
    }

    private static InventoryReserveRequest.Item item(int quantity) {
        InventoryReserveRequest.Item item = new InventoryReserveRequest.Item();
        item.setProductId(1001L);
        item.setQuantity(quantity);
        return item;
    }

    private static InventoryReservation reservation(InventoryReservation.State state,
                                                    int quantity,
                                                    String requestHash) {
        InventoryReservation reservation = new InventoryReservation();
        reservation.setReservationId(1L);
        reservation.setTenantId(7L);
        reservation.setOrderNo("ORD-1");
        reservation.setProductId(1001L);
        reservation.setQuantity(quantity);
        reservation.setRequestHash(requestHash);
        reservation.setExpireTime(LocalDateTime.now().plusMinutes(30));
        reservation.setState(state);
        reservation.setVersion(0);
        return reservation;
    }
}
