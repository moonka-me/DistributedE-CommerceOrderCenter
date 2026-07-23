package com.alibaba.order.common.idempotent;

import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class IdempotentService {
    private final IdempotencyStore store;
    private final ThreadLocal<Map<String, IdempotencyStore.Lease>> legacyLeases =
        ThreadLocal.withInitial(HashMap::new);

    public IdempotentService(IdempotencyStore store) {
        this.store = store;
    }

    public IdempotentService(StringRedisTemplate redisTemplate) {
        this(new RedisIdempotencyStore(redisTemplate));
    }

    public Optional<IdempotencyStore.Lease> tryAcquire(String key, Duration ttl) {
        return store.tryAcquire(key, ttl);
    }

    public Optional<String> getResult(String key) {
        return store.getResult(key);
    }

    public void markSuccess(IdempotencyStore.Lease lease, String result, Duration ttl) {
        store.markSuccess(lease, result, ttl);
    }

    public boolean release(IdempotencyStore.Lease lease) {
        return store.release(lease);
    }

    /**
     * Compatibility methods for callers being migrated to owner-aware leases.
     * New command code should retain the returned Lease and use the overloads above.
     * The compatibility lease is bound to the acquiring thread; asynchronous callers
     * must use the owner-aware methods to preserve compare-owner semantics.
     */
    @Deprecated
    public boolean acquire(String key, Duration ttl) {
        Optional<IdempotencyStore.Lease> lease = tryAcquire(key, ttl);
        lease.ifPresent(value -> legacyLeases.get().put(key, value));
        return lease.isPresent();
    }

    @Deprecated
    public void markSuccess(String key, String result, Duration ttl) {
        IdempotencyStore.Lease lease = findLegacyLease(key);
        if (lease != null) {
            markSuccess(lease, result, ttl);
            removeLegacyLease(key);
        }
    }

    @Deprecated
    public void releaseOnFailure(String key) {
        IdempotencyStore.Lease lease = findLegacyLease(key);
        if (lease != null) {
            release(lease);
            removeLegacyLease(key);
        }
    }

    private IdempotencyStore.Lease findLegacyLease(String key) {
        return legacyLeases.get().get(key);
    }

    private void removeLegacyLease(String key) {
        Map<String, IdempotencyStore.Lease> leases = legacyLeases.get();
        leases.remove(key);
        if (leases.isEmpty()) {
            legacyLeases.remove();
        }
    }
}
