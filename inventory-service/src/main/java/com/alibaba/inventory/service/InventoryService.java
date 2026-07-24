package com.alibaba.inventory.service;

import com.alibaba.inventory.dto.InventoryReserveRequest;
import com.alibaba.inventory.dto.ResourceCommandRequest;
import com.alibaba.inventory.entity.Inventory;

public interface InventoryService {
    void reserve(InventoryReserveRequest request);

    void confirm(ResourceCommandRequest request);

    void release(ResourceCommandRequest request);

    void restock(ResourceCommandRequest request);

    void expireReservation(Long reservationId);

    boolean tryDeductStock(Long productId, Integer quantity);

    boolean confirmDeductStock(Long productId, Integer quantity);

    boolean cancelDeductStock(Long productId, Integer quantity);

    Inventory getInventory(Long productId);

    void warmUpInventory(Long productId);
}
