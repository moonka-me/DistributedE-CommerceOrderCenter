package com.alibaba.inventory.service.impl;

import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.util.RedisDistributedLock;
import com.alibaba.inventory.entity.Inventory;
import com.alibaba.inventory.mapper.InventoryMapper;
import com.alibaba.inventory.service.InventoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

/**
 * 库存服务实现（Seata TCC模式）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryServiceImpl implements InventoryService {
    
    private final InventoryMapper inventoryMapper;
    private final StringRedisTemplate redisTemplate;
    private final RedisDistributedLock distributedLock;
    
    private static final String INVENTORY_CACHE_PREFIX = "inventory:";
    private static final String LOCK_PREFIX = "inventory_lock:";
    private static final int CACHE_EXPIRE_SECONDS = 3600;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean tryDeductStock(Long productId, Integer quantity) {
        String lockKey = LOCK_PREFIX + productId;
        String lockValue = distributedLock.lock(lockKey, 10);
        
        if (lockValue == null) {
            log.warn("获取库存锁失败: productId={}", productId);
            throw new BusinessException("系统繁忙，请稍后重试");
        }
        
        try {
            // 1. 检查Redis缓存库存
            String cacheKey = INVENTORY_CACHE_PREFIX + productId;
            String cachedStock = redisTemplate.opsForValue().get(cacheKey);
            
            if (cachedStock != null) {
                int availableStock = Integer.parseInt(cachedStock);
                if (availableStock < quantity) {
                    log.warn("库存不足（缓存）: productId={}, available={}, required={}", 
                        productId, availableStock, quantity);
                    return false;
                }
            }
            
            // 2. 数据库预扣减库存（从可用库存转为锁定库存）
            int result = inventoryMapper.deductStock(productId, quantity);
            if (result == 0) {
                log.warn("库存不足（数据库）: productId={}, quantity={}", productId, quantity);
                return false;
            }
            
            // 3. 更新Redis缓存
            Inventory inventory = inventoryMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Inventory>()
                    .eq(Inventory::getProductId, productId)
                    .last("LIMIT 1")
            );
            if (inventory != null) {
                redisTemplate.opsForValue().set(cacheKey, 
                    String.valueOf(inventory.getAvailableStock()),
                    Duration.ofSeconds(CACHE_EXPIRE_SECONDS));
            }
            
            log.info("库存预扣减成功: productId={}, quantity={}", productId, quantity);
            return true;
            
        } finally {
            distributedLock.unlock(lockKey, lockValue);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean confirmDeductStock(Long productId, Integer quantity) {
        // 确认扣减：从锁定库存中移除（实际已扣减）
        int result = inventoryMapper.confirmDeductStock(productId, quantity);
        if (result == 0) {
            log.warn("确认扣减库存失败: productId={}, quantity={}", productId, quantity);
            return false;
        }
        
        // 更新缓存
        updateCache(productId);
        
        log.info("库存确认扣减成功: productId={}, quantity={}", productId, quantity);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean cancelDeductStock(Long productId, Integer quantity) {
        // 回滚库存：从锁定库存转回可用库存
        int result = inventoryMapper.rollbackStock(productId, quantity);
        if (result == 0) {
            log.warn("回滚库存失败: productId={}, quantity={}", productId, quantity);
            return false;
        }
        
        // 更新缓存
        updateCache(productId);
        
        log.info("库存回滚成功: productId={}, quantity={}", productId, quantity);
        return true;
    }

    @Override
    public Inventory getInventory(Long productId) {
        // 先查缓存
        String cacheKey = INVENTORY_CACHE_PREFIX + productId;
        String cachedStock = redisTemplate.opsForValue().get(cacheKey);
        
        if (cachedStock != null) {
            log.debug("从缓存获取库存: productId={}", productId);
            // 简化处理，实际应该返回完整对象
        }
        
        // 查数据库
        Inventory inventory = inventoryMapper.selectOne(
            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Inventory>()
                .eq(Inventory::getProductId, productId)
                .last("LIMIT 1")
        );
        
        if (inventory != null) {
            // 回写缓存
            redisTemplate.opsForValue().set(cacheKey, 
                String.valueOf(inventory.getAvailableStock()),
                Duration.ofSeconds(CACHE_EXPIRE_SECONDS));
        }
        
        return inventory;
    }

    @Override
    public void warmUpInventory(Long productId) {
        Inventory inventory = getInventory(productId);
        if (inventory != null) {
            String cacheKey = INVENTORY_CACHE_PREFIX + productId;
            redisTemplate.opsForValue().set(cacheKey, 
                String.valueOf(inventory.getAvailableStock()),
                Duration.ofSeconds(CACHE_EXPIRE_SECONDS));
            log.info("库存预热成功: productId={}, stock={}", 
                productId, inventory.getAvailableStock());
        }
    }
    
    /**
     * 更新缓存
     */
    private void updateCache(Long productId) {
        Inventory inventory = inventoryMapper.selectOne(
            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Inventory>()
                .eq(Inventory::getProductId, productId)
                .last("LIMIT 1")
        );
        
        if (inventory != null) {
            String cacheKey = INVENTORY_CACHE_PREFIX + productId;
            redisTemplate.opsForValue().set(cacheKey, 
                String.valueOf(inventory.getAvailableStock()),
                Duration.ofSeconds(CACHE_EXPIRE_SECONDS));
        }
    }
}
