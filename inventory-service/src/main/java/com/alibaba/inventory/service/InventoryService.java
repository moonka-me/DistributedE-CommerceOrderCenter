package com.alibaba.inventory.service;

import com.alibaba.inventory.entity.Inventory;

public interface InventoryService {
    /**
     * 预扣减库存（Try阶段）
     */
    boolean tryDeductStock(Long productId, Integer quantity);
    
    /**
     * 确认扣减库存（Confirm阶段）
     */
    boolean confirmDeductStock(Long productId, Integer quantity);
    
    /**
     * 回滚库存（Cancel阶段）
     */
    boolean cancelDeductStock(Long productId, Integer quantity);
    
    /**
     * 查询库存
     */
    Inventory getInventory(Long productId);
    
    /**
     * 库存预热（加载到Redis）
     */
    void warmUpInventory(Long productId);
}
