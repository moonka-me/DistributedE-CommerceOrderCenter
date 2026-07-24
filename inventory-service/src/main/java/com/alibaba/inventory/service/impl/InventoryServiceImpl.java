package com.alibaba.inventory.service.impl;

import com.alibaba.inventory.dto.InventoryReserveRequest;
import com.alibaba.inventory.dto.ResourceCommandRequest;
import com.alibaba.inventory.entity.Inventory;
import com.alibaba.inventory.entity.InventoryReservation;
import com.alibaba.inventory.mapper.InventoryMapper;
import com.alibaba.inventory.mapper.InventoryReservationMapper;
import com.alibaba.inventory.service.InventoryService;
import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.exception.IdempotencyConflictException;
import com.alibaba.order.common.result.ErrorCode;
import com.alibaba.order.common.util.RedisDistributedLock;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryServiceImpl implements InventoryService {
    private static final String INVENTORY_CACHE_PREFIX = "inventory:";
    private static final String LOCK_PREFIX = "inventory_lock:";
    private static final int CACHE_EXPIRE_SECONDS = 3600;
    private static final Duration RESERVATION_TTL = Duration.ofMinutes(30);

    private final InventoryMapper inventoryMapper;
    private final InventoryReservationMapper reservationMapper;
    private final StringRedisTemplate redisTemplate;
    private final RedisDistributedLock distributedLock;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reserve(InventoryReserveRequest request) {
        validateIdentity(request == null ? null : request.getTenantId(),
            request == null ? null : request.getOrderNo(),
            request == null ? null : request.getRequestId());
        List<InventoryReserveRequest.Item> items = normalizedItems(request.getItems());
        String requestHash = request.canonicalHash();

        for (InventoryReserveRequest.Item item : items) {
            reserveItem(request, item, requestHash);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirm(ResourceCommandRequest request) {
        applyCommand(request, InventoryReservation.State.RESERVED,
            InventoryReservation.State.CONFIRMED, inventoryMapper::confirmStock);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void release(ResourceCommandRequest request) {
        applyCommand(request, InventoryReservation.State.RESERVED,
            InventoryReservation.State.RELEASED, inventoryMapper::releaseReservedStock);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restock(ResourceCommandRequest request) {
        applyCommand(request, InventoryReservation.State.CONFIRMED,
            InventoryReservation.State.RESTOCKED, inventoryMapper::restockConfirmed);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void expireReservation(Long reservationId) {
        if (reservationId == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "reservationId must not be null");
        }
        InventoryReservation reservation = reservationMapper.selectById(reservationId);
        LocalDateTime now = LocalDateTime.now();
        if (reservation == null
            || reservation.getState() != InventoryReservation.State.RESERVED
            || reservation.getExpireTime() == null
            || reservation.getExpireTime().isAfter(now)) {
            return;
        }

        int transitioned = reservationMapper.transition(
            reservation.getReservationId(),
            InventoryReservation.State.RESERVED,
            reservation.getVersion(),
            InventoryReservation.State.EXPIRED,
            now
        );
        if (transitioned == 0) {
            return;
        }
        requireStockMutation(
            inventoryMapper.releaseReservedStock(reservation.getProductId(), reservation.getQuantity()),
            reservation.getProductId(),
            "expire"
        );
        evictCacheAfterCommit(reservation.getProductId());
    }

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
            String cachedStock = redisTemplate.opsForValue()
                .get(INVENTORY_CACHE_PREFIX + productId);
            if (cachedStock != null && Integer.parseInt(cachedStock) < quantity) {
                return false;
            }

            int result = inventoryMapper.deductStock(productId, quantity);
            if (result == 0) {
                return false;
            }
            evictCacheAfterCommit(productId);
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
        evictCacheAfterCommit(productId);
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
        evictCacheAfterCommit(productId);
        log.info("Inventory deduction cancelled: productId={}, quantity={}", productId, quantity);
        return true;
    }

    @Override
    public Inventory getInventory(Long productId) {
        if (productId == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "productId must not be null");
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

    private void reserveItem(InventoryReserveRequest request,
                             InventoryReserveRequest.Item item,
                             String requestHash) {
        InventoryReservation existing = reservationMapper.selectByOrderProduct(
            request.getTenantId(), request.getOrderNo(), item.getProductId());
        if (existing != null) {
            validateMatchingReserve(existing, item, requestHash);
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        InventoryReservation reservation = new InventoryReservation();
        reservation.setTenantId(request.getTenantId());
        reservation.setOrderNo(request.getOrderNo());
        reservation.setProductId(item.getProductId());
        reservation.setQuantity(item.getQuantity());
        reservation.setRequestId(request.getRequestId());
        reservation.setRequestHash(requestHash);
        reservation.setExpireTime(now.plus(RESERVATION_TTL));
        reservation.setState(InventoryReservation.State.RESERVED);
        reservation.setVersion(0);
        reservation.setCreateTime(now);
        reservation.setUpdateTime(now);
        reservation.setDeleted(0);

        try {
            if (reservationMapper.insert(reservation) != 1) {
                throw new BusinessException("Failed to persist inventory reservation");
            }
        } catch (DuplicateKeyException exception) {
            InventoryReservation winner = reservationMapper.selectByOrderProduct(
                request.getTenantId(), request.getOrderNo(), item.getProductId());
            if (winner == null) {
                throw exception;
            }
            validateMatchingReserve(winner, item, requestHash);
            return;
        }

        requireStockMutation(
            inventoryMapper.reserveStock(item.getProductId(), item.getQuantity()),
            item.getProductId(),
            "reserve"
        );
        evictCacheAfterCommit(item.getProductId());
    }

    private void applyCommand(ResourceCommandRequest request,
                              InventoryReservation.State expectedState,
                              InventoryReservation.State targetState,
                              StockMutation stockMutation) {
        validateIdentity(request == null ? null : request.getTenantId(),
            request == null ? null : request.getOrderNo(),
            request == null ? null : request.getRequestId());
        List<InventoryReserveRequest.Item> items = normalizedItems(request.getItems());

        for (InventoryReserveRequest.Item item : items) {
            InventoryReservation reservation = reservationMapper.selectByOrderProduct(
                request.getTenantId(), request.getOrderNo(), item.getProductId());
            validateCommandReservation(reservation, item, request.getOrderNo());
            if (reservation.getState() == targetState) {
                continue;
            }
            if (reservation.getState() != expectedState) {
                throw new IdempotencyConflictException(
                    "Inventory reservation cannot transition from " + reservation.getState()
                        + " to " + targetState);
            }

            int transitioned = reservationMapper.transition(
                reservation.getReservationId(), expectedState, reservation.getVersion(), targetState,
                LocalDateTime.now());
            if (transitioned == 0) {
                InventoryReservation latest = reservationMapper.selectByOrderProduct(
                    request.getTenantId(), request.getOrderNo(), item.getProductId());
                validateCommandReservation(latest, item, request.getOrderNo());
                if (latest.getState() == targetState) {
                    continue;
                }
                throw new IdempotencyConflictException("Inventory reservation changed concurrently");
            }

            requireStockMutation(stockMutation.apply(item.getProductId(), item.getQuantity()),
                item.getProductId(), targetState.name().toLowerCase());
            evictCacheAfterCommit(item.getProductId());
        }
    }

    private void validateMatchingReserve(InventoryReservation reservation,
                                         InventoryReserveRequest.Item item,
                                         String requestHash) {
        if (!Objects.equals(reservation.getQuantity(), item.getQuantity())
            || !Objects.equals(reservation.getRequestHash(), requestHash)) {
            throw new IdempotencyConflictException(
                "Order already has a different inventory reservation for product "
                    + item.getProductId());
        }
    }

    private void validateCommandReservation(InventoryReservation reservation,
                                            InventoryReserveRequest.Item item,
                                            String orderNo) {
        if (reservation == null) {
            throw new IdempotencyConflictException(
                "Inventory reservation does not exist for order " + orderNo
                    + " and product " + item.getProductId());
        }
        if (!Objects.equals(reservation.getQuantity(), item.getQuantity())) {
            throw new IdempotencyConflictException(
                "Inventory command quantity conflicts for product " + item.getProductId());
        }
    }

    private List<InventoryReserveRequest.Item> normalizedItems(
        List<InventoryReserveRequest.Item> items) {
        if (items == null || items.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "items must not be empty");
        }
        Set<Long> productIds = new HashSet<>();
        for (InventoryReserveRequest.Item item : items) {
            if (item == null || item.getProductId() == null || item.getProductId() <= 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "item.productId must be greater than 0");
            }
            validate(item.getProductId(), item.getQuantity());
            if (!productIds.add(item.getProductId())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "items must not contain duplicate productId " + item.getProductId());
            }
        }
        return items.stream()
            .sorted(Comparator.comparing(InventoryReserveRequest.Item::getProductId))
            .toList();
    }

    private void validateIdentity(Long tenantId, String orderNo, String requestId) {
        if (tenantId == null || tenantId <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                "tenantId must be greater than 0");
        }
        if (orderNo == null || orderNo.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "orderNo must not be blank");
        }
        if (requestId == null || requestId.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "requestId must not be blank");
        }
    }

    private void requireStockMutation(int affectedRows, Long productId, String operation) {
        if (affectedRows == 0) {
            throw new BusinessException(ErrorCode.CONFLICT,
                "Inventory " + operation + " failed for product " + productId);
        }
    }

    private void evictCacheAfterCommit(Long productId) {
        Runnable eviction = () -> redisTemplate.delete(INVENTORY_CACHE_PREFIX + productId);
        if (TransactionSynchronizationManager.isActualTransactionActive()
            && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        eviction.run();
                    }
                });
            return;
        }
        eviction.run();
    }

    private void writeCache(Long productId, Integer availableStock) {
        redisTemplate.opsForValue().set(
            INVENTORY_CACHE_PREFIX + productId,
            String.valueOf(availableStock),
            Duration.ofSeconds(CACHE_EXPIRE_SECONDS)
        );
    }

    private void validate(Long productId, Integer quantity) {
        if (productId == null || productId <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                "productId must be greater than 0");
        }
        if (quantity == null || quantity <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                "quantity must be greater than 0");
        }
    }

    @FunctionalInterface
    private interface StockMutation {
        int apply(Long productId, Integer quantity);
    }
}
