package com.alibaba.inventory.service;

import com.alibaba.inventory.dto.InventoryReserveRequest;
import com.alibaba.inventory.entity.InventoryReservation;
import com.alibaba.inventory.mapper.InventoryMapper;
import com.alibaba.inventory.mapper.InventoryReservationMapper;
import com.alibaba.inventory.service.impl.InventoryServiceImpl;
import com.alibaba.order.common.util.RedisDistributedLock;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InventoryReservationConcurrencyTest {
    @Test
    void shouldReserveStockOnceForConcurrentDuplicateRequests() throws Exception {
        InventoryMapper inventoryMapper = mock(InventoryMapper.class);
        InventoryReservationMapper reservationMapper = mock(InventoryReservationMapper.class);
        Map<String, InventoryReservation> reservations = new ConcurrentHashMap<>();
        AtomicInteger availableStock = new AtomicInteger(10);
        AtomicInteger stockUpdates = new AtomicInteger();

        when(reservationMapper.selectByOrderProduct(7L, "ORD-1", 1001L))
            .thenAnswer(invocation -> reservations.get("7:ORD-1:1001"));
        when(reservationMapper.insert(any(InventoryReservation.class))).thenAnswer(invocation -> {
            InventoryReservation reservation = invocation.getArgument(0);
            reservation.setReservationId(1L);
            InventoryReservation previous = reservations.putIfAbsent("7:ORD-1:1001", reservation);
            if (previous != null) {
                throw new DuplicateKeyException("duplicate reservation");
            }
            return 1;
        });
        when(inventoryMapper.reserveStock(1001L, 2)).thenAnswer(invocation -> {
            stockUpdates.incrementAndGet();
            return availableStock.getAndAdd(-2) >= 2 ? 1 : 0;
        });

        InventoryService service = new InventoryServiceImpl(
            inventoryMapper,
            reservationMapper,
            mock(StringRedisTemplate.class),
            mock(RedisDistributedLock.class)
        );
        InventoryReserveRequest request = request();
        int workers = 20;
        ExecutorService executor = Executors.newFixedThreadPool(workers);
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> futures = new java.util.ArrayList<>();
            for (int index = 0; index < workers; index++) {
                futures.add(executor.submit((java.util.concurrent.Callable<Void>) () -> {
                    ready.countDown();
                    assertTrue(start.await(10, TimeUnit.SECONDS));
                    service.reserve(request);
                    return null;
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, reservations.size());
        assertEquals(1, stockUpdates.get());
        assertEquals(8, availableStock.get());
    }

    private static InventoryReserveRequest request() {
        InventoryReserveRequest.Item item = new InventoryReserveRequest.Item();
        item.setProductId(1001L);
        item.setQuantity(2);
        InventoryReserveRequest request = new InventoryReserveRequest();
        request.setTenantId(7L);
        request.setOrderNo("ORD-1");
        request.setRequestId("REQ-1");
        request.setItems(List.of(item));
        return request;
    }
}
