package com.alibaba.payment.service;

import com.alibaba.order.common.idempotent.IdempotentService;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

class MemoryIdempotentService extends IdempotentService {
    private static final String PROCESSING = "PROCESSING";
    private final Map<String, String> store = new ConcurrentHashMap<>();

    MemoryIdempotentService() {
        super(null);
    }

    @Override
    public boolean acquire(String key, Duration ttl) {
        return store.putIfAbsent(key, PROCESSING) == null;
    }

    @Override
    public Optional<String> getResult(String key) {
        String value = store.get(key);
        if (value == null || PROCESSING.equals(value)) {
            return Optional.empty();
        }
        return Optional.of(value);
    }

    @Override
    public void markSuccess(String key, String result, Duration ttl) {
        store.put(key, result);
    }

    @Override
    public void releaseOnFailure(String key) {
        store.remove(key);
    }
}
