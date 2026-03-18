package com.alibaba.inventory.controller;

import com.alibaba.order.common.result.Result;
import com.alibaba.inventory.entity.Inventory;
import com.alibaba.inventory.service.InventoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

/**
 * 库存控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {
    
    private final InventoryService inventoryService;

    /**
     * 预扣减库存（Try阶段）
     */
    @PostMapping("/try-deduct")
    public Result<Boolean> tryDeductStock(
            @RequestParam Long productId,
            @RequestParam Integer quantity) {
        boolean success = inventoryService.tryDeductStock(productId, quantity);
        return Result.success(success);
    }

    /**
     * 确认扣减库存（Confirm阶段）
     */
    @PostMapping("/confirm-deduct")
    public Result<Boolean> confirmDeductStock(
            @RequestParam Long productId,
            @RequestParam Integer quantity) {
        boolean success = inventoryService.confirmDeductStock(productId, quantity);
        return Result.success(success);
    }

    /**
     * 回滚库存（Cancel阶段）
     */
    @PostMapping("/cancel-deduct")
    public Result<Boolean> cancelDeductStock(
            @RequestParam Long productId,
            @RequestParam Integer quantity) {
        boolean success = inventoryService.cancelDeductStock(productId, quantity);
        return Result.success(success);
    }

    /**
     * 查询库存
     */
    @GetMapping("/{productId}")
    public Result<Inventory> getInventory(@PathVariable Long productId) {
        Inventory inventory = inventoryService.getInventory(productId);
        return Result.success(inventory);
    }

    /**
     * 库存预热
     */
    @PostMapping("/warm-up/{productId}")
    public Result<Void> warmUpInventory(@PathVariable Long productId) {
        inventoryService.warmUpInventory(productId);
        return Result.success();
    }
}
