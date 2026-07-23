package com.alibaba.inventory.service.impl;

import com.alibaba.inventory.entity.Inventory;
import com.alibaba.inventory.mapper.InventoryMapper;
import com.alibaba.inventory.service.InventoryService;
import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.util.RedisDistributedLock;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryServiceImpl implements InventoryService {
    private static final String INVENTORY_CACHE_PREFIX = "inventory:";
    private static final String LOCK_PREFIX = "inventory_lock:";
    private static final int CACHE_EXPIRE_SECONDS = 3600;

    private final InventoryMapper inventoryMapper;
    private final StringRedisTemplate redisTemplate;
    private final RedisDistributedLock distributedLock;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean tryDeductStock(Long productId, Integer quantity) {
        validate(productId, quantity);
        String lockKey = LOCK_PREFIX + productId;
        String lockValue = distributedLock.lock(lockKey, 10);
        if (lockValue == null) {
            throw new BusinessException("Inventory is busy, please retry later");
        }

        try {
            String cacheKey = INVENTORY_CACHE_PREFIX + productId;
            String cachedStock = redisTemplate.opsForValue().get(cacheKey);
            if (cachedStock != null && Integer.parseInt(cachedStock) < quantity) {
                return false;
            }

            int result = inventoryMapper.deductStock(productId, quantity);
            if (result == 0) {
                return false;
            }

            updateCache(productId);
            log.info("Inventory pre-deducted: productId={}, quantity={}", productId, quantity);
            return true;
        } finally {
            distributedLock.unlock(lockKey, lockValue);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean confirmDeductStock(Long productId, Integer quantity) {
        validate(productId, quantity);
        int result = inventoryMapper.confirmDeductStock(productId, quantity);
        if (result == 0) {
            return false;
        }
        updateCache(productId);
        log.info("Inventory deduction confirmed: productId={}, quantity={}", productId, quantity);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean cancelDeductStock(Long productId, Integer quantity) {
        validate(productId, quantity);
        int result = inventoryMapper.rollbackStock(productId, quantity);
        if (result == 0) {
            return false;
        }
        updateCache(productId);
        log.info("Inventory deduction cancelled: productId={}, quantity={}", productId, quantity);
        return true;
    }

    @Override
    public Inventory getInventory(Long productId) {
        if (productId == null) {
            throw new BusinessException("productId must not be null");
        }
        Inventory inventory = inventoryMapper.selectOne(new LambdaQueryWrapper<Inventory>()
            .eq(Inventory::getProductId, productId)
            .last("LIMIT 1"));
        if (inventory != null) {
            writeCache(productId, inventory.getAvailableStock());
        }
        return inventory;
    }

    @Override
    public void warmUpInventory(Long productId) {
        Inventory inventory = getInventory(productId);
        if (inventory != null) {
            writeCache(productId, inventory.getAvailableStock());
        }
    }

    private void updateCache(Long productId) {
        Inventory inventory = inventoryMapper.selectOne(new LambdaQueryWrapper<Inventory>()
            .eq(Inventory::getProductId, productId)
            .last("LIMIT 1"));
        if (inventory != null) {
            writeCache(productId, inventory.getAvailableStock());
        }
    }

    private void writeCache(Long productId, Integer availableStock) {
        redisTemplate.opsForValue().set(
            INVENTORY_CACHE_PREFIX + productId,
            String.valueOf(availableStock),
            Duration.ofSeconds(CACHE_EXPIRE_SECONDS)
        );
    }

    private void validate(Long productId, Integer quantity) {
        if (productId == null) {
            throw new BusinessException("productId must not be null");
        }
        if (quantity == null || quantity <= 0) {
            throw new BusinessException("quantity must be greater than 0");
        }
    }
}
