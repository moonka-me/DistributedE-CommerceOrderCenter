package com.alibaba.inventory.controller;

import com.alibaba.inventory.dto.InventoryReserveRequest;
import com.alibaba.inventory.dto.ResourceCommandRequest;
import com.alibaba.inventory.entity.Inventory;
import com.alibaba.inventory.service.InventoryService;
import com.alibaba.order.common.result.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {
    private final InventoryService inventoryService;

    @PostMapping("/reservations")
    public Result<Void> reserve(@Valid @RequestBody InventoryReserveRequest request) {
        inventoryService.reserve(request);
        return Result.success();
    }

    @PostMapping("/confirm")
    public Result<Void> confirm(@Valid @RequestBody ResourceCommandRequest request) {
        inventoryService.confirm(request);
        return Result.success();
    }

    @PostMapping("/release")
    public Result<Void> release(@Valid @RequestBody ResourceCommandRequest request) {
        inventoryService.release(request);
        return Result.success();
    }

    @PostMapping("/restock")
    public Result<Void> restock(@Valid @RequestBody ResourceCommandRequest request) {
        inventoryService.restock(request);
        return Result.success();
    }

    @PostMapping("/try-deduct")
    public Result<Boolean> tryDeductStock(@RequestParam Long productId,
                                          @RequestParam Integer quantity) {
        return Result.success(inventoryService.tryDeductStock(productId, quantity));
    }

    @PostMapping("/confirm-deduct")
    public Result<Boolean> confirmDeductStock(@RequestParam Long productId,
                                              @RequestParam Integer quantity) {
        return Result.success(inventoryService.confirmDeductStock(productId, quantity));
    }

    @PostMapping("/cancel-deduct")
    public Result<Boolean> cancelDeductStock(@RequestParam Long productId,
                                             @RequestParam Integer quantity) {
        return Result.success(inventoryService.cancelDeductStock(productId, quantity));
    }

    @GetMapping("/{productId}")
    public Result<Inventory> getInventory(@PathVariable Long productId) {
        return Result.success(inventoryService.getInventory(productId));
    }

    @PostMapping("/warm-up/{productId}")
    public Result<Void> warmUpInventory(@PathVariable Long productId) {
        inventoryService.warmUpInventory(productId);
        return Result.success();
    }
}
