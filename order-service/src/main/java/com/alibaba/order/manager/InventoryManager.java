package com.alibaba.order.manager;

import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Component
public class InventoryManager {
    private static final ParameterizedTypeReference<Result<Boolean>> BOOLEAN_RESULT =
        new ParameterizedTypeReference<>() {
        };

    private final RestTemplate restTemplate;
    private final String inventoryBaseUrl;
    private final boolean failOpen;

    public InventoryManager(RestTemplate orderRestTemplate,
                            @Value("${order.dependency.inventory.base-url:http://localhost:8082}") String inventoryBaseUrl,
                            @Value("${order.dependency.inventory.fail-open:false}") boolean failOpen) {
        this.restTemplate = orderRestTemplate;
        this.inventoryBaseUrl = trimTrailingSlash(inventoryBaseUrl);
        this.failOpen = failOpen;
    }

    public void deduct(Long productId, Integer quantity) {
        validate(productId, quantity);
        boolean success = invokeInventory("/api/inventory/try-deduct", productId, quantity, "deduct");
        if (!success) {
            throw new BusinessException("Insufficient inventory: productId=" + productId);
        }
        log.info("Inventory deducted: productId={}, quantity={}", productId, quantity);
    }

    public void release(Long productId, Integer quantity) {
        validate(productId, quantity);
        boolean success = invokeInventory("/api/inventory/cancel-deduct", productId, quantity, "release");
        if (!success) {
            throw new BusinessException("Inventory release failed: productId=" + productId);
        }
        log.info("Inventory released: productId={}, quantity={}", productId, quantity);
    }

    private boolean invokeInventory(String path, Long productId, Integer quantity, String operation) {
        try {
            Result<Boolean> result = restTemplate.exchange(
                inventoryBaseUrl + path + "?productId={productId}&quantity={quantity}",
                HttpMethod.POST,
                null,
                BOOLEAN_RESULT,
                productId,
                quantity
            ).getBody();
            if (result == null || result.getCode() == null || result.getCode() != 200) {
                throw new BusinessException("Inventory " + operation + " rejected");
            }
            return Boolean.TRUE.equals(result.getData());
        } catch (RuntimeException ex) {
            if (failOpen) {
                log.warn("Inventory dependency is fail-open, skip {}: productId={}, quantity={}, error={}",
                    operation, productId, quantity, ex.getMessage());
                return true;
            }
            if (ex instanceof BusinessException) {
                throw (BusinessException) ex;
            }
            throw new BusinessException("Inventory " + operation + " failed: " + ex.getMessage());
        }
    }

    private void validate(Long productId, Integer quantity) {
        if (productId == null || quantity == null || quantity <= 0) {
            throw new BusinessException("Invalid inventory request");
        }
    }

    private String trimTrailingSlash(String value) {
        if (value == null || value.isBlank()) {
            return "http://localhost:8082";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
