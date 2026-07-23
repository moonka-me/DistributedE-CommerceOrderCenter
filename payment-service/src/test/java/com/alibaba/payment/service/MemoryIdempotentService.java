package com.alibaba.payment.service;

import com.alibaba.order.common.idempotent.IdempotentService;
import com.alibaba.order.common.idempotent.IdempotencyStore;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

class MemoryIdempotentService extends IdempotentService {
    private final ConcurrentHashMap<String, Entry> store = new ConcurrentHashMap<>();

    MemoryIdempotentService() {
        super((IdempotencyStore) null);
    }

    @Override
    public Optional<IdempotencyStore.Lease> tryAcquire(String key, Duration ttl) {
        IdempotencyStore.Lease lease = new IdempotencyStore.Lease(key, UUID.randomUUID().toString());
        return store.putIfAbsent(key, new Entry(lease, null)) == null ? Optional.of(lease) : Optional.empty();
    }

    @Override
    public Optional<String> getResult(String key) {
        Entry entry = store.get(key);
        return entry == null || entry.result == null ? Optional.empty() : Optional.of(entry.result);
    }

    @Override
    public void markSuccess(IdempotencyStore.Lease lease, String result, Duration ttl) {
        store.computeIfPresent(lease.key(), (key, entry) ->
            entry.lease.owner().equals(lease.owner()) ? new Entry(lease, result) : entry);
    }

    @Override
    public boolean release(IdempotencyStore.Lease lease) {
        AtomicBoolean released = new AtomicBoolean();
        store.computeIfPresent(lease.key(), (key, entry) -> {
            if (entry.lease.owner().equals(lease.owner())) {
                released.set(true);
                return null;
            }
            return entry;
        });
        return released.get();
    }

    @Override
    @Deprecated
    public boolean acquire(String key, Duration ttl) {
        throw new AssertionError("command code must use owner-aware leases");
    }

    private record Entry(IdempotencyStore.Lease lease, String result) {
    }
}
