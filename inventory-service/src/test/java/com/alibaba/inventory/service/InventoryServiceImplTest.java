package com.alibaba.inventory.service;

import com.alibaba.inventory.entity.Inventory;
import com.alibaba.inventory.mapper.InventoryMapper;
import com.alibaba.inventory.service.impl.InventoryServiceImpl;
import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.util.RedisDistributedLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InventoryServiceImplTest {
    private final InventoryMapper inventoryMapper = mock(InventoryMapper.class);
    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    private final RedisDistributedLock distributedLock = mock(RedisDistributedLock.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valueOperations = mock(ValueOperations.class);

    private InventoryService inventoryService;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(distributedLock.lock(anyString(), anyLong())).thenReturn("lock-value");
        inventoryService = new InventoryServiceImpl(inventoryMapper, redisTemplate, distributedLock);
    }

    @Test
    void shouldPreDeductStockWhenCacheAndDbAllow() {
        when(valueOperations.get("inventory:1001")).thenReturn("10");
        when(inventoryMapper.deductStock(1001L, 2)).thenReturn(1);
        when(inventoryMapper.selectOne(any())).thenReturn(inventory(8));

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
    void shouldConfirmAndRollbackStock() {
        when(inventoryMapper.confirmDeductStock(1001L, 2)).thenReturn(1);
        when(inventoryMapper.rollbackStock(1001L, 2)).thenReturn(1);
        when(inventoryMapper.selectOne(any())).thenReturn(inventory(8));

        assertTrue(inventoryService.confirmDeductStock(1001L, 2));
        assertTrue(inventoryService.cancelDeductStock(1001L, 2));
    }

    @Test
    void shouldValidateQuantity() {
        assertThrows(BusinessException.class, () -> inventoryService.tryDeductStock(1001L, 0));
        assertThrows(BusinessException.class, () -> inventoryService.confirmDeductStock(1001L, -1));
        assertThrows(BusinessException.class, () -> inventoryService.cancelDeductStock(null, 1));
    }

    private Inventory inventory(Integer availableStock) {
        Inventory inventory = new Inventory();
        inventory.setProductId(1001L);
        inventory.setAvailableStock(availableStock);
        return inventory;
    }
}
