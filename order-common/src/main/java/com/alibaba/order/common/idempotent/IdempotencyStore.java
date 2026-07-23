package com.alibaba.order.common.idempotent;

import java.time.Duration;
import java.util.Optional;

/**
 * A concurrency accelerator for request idempotency.
 * Durable uniqueness and command records remain the source of truth.
 */
public interface IdempotencyStore {
    Optional<Lease> tryAcquire(String key, Duration ttl);

    Optional<String> getResult(String key);

    void markSuccess(Lease lease, String result, Duration ttl);

    boolean release(Lease lease);

    record Lease(String key, String owner) {
        public Lease {
            if (key == null || key.isBlank()) {
                throw new IllegalArgumentException("idempotency key must not be blank");
            }
            if (owner == null || owner.isBlank()) {
                throw new IllegalArgumentException("idempotency owner must not be blank");
            }
        }
    }
}
