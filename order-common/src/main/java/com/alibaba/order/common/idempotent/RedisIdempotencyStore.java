package com.alibaba.order.common.idempotent;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;

public class RedisIdempotencyStore implements IdempotencyStore {
    private static final String PROCESSING_PREFIX = "PROCESSING:";
    private static final String SUCCESS_PREFIX = "SUCCESS:";

    private static final DefaultRedisScript<Long> MARK_SUCCESS_SCRIPT = new DefaultRedisScript<>(
        "if redis.call('get', KEYS[1]) == ARGV[1] then "
            + "redis.call('set', KEYS[1], ARGV[2], 'PX', ARGV[3]); return 1; "
            + "end; return 0;",
        Long.class);

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
        "if redis.call('get', KEYS[1]) == ARGV[1] then "
            + "return redis.call('del', KEYS[1]); "
            + "end; return 0;",
        Long.class);

    private final StringRedisTemplate redisTemplate;

    public RedisIdempotencyStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public Optional<Lease> tryAcquire(String key, Duration ttl) {
        validate(key, ttl);
        String owner = UUID.randomUUID().toString();
        Boolean acquired = redisTemplate.opsForValue()
            .setIfAbsent(key, PROCESSING_PREFIX + owner, ttl);
        return Boolean.TRUE.equals(acquired)
            ? Optional.of(new Lease(key, owner))
            : Optional.empty();
    }

    @Override
    public Optional<String> getResult(String key) {
        validateKey(key);
        String value = redisTemplate.opsForValue().get(key);
        if (value == null || "PROCESSING".equals(value) || value.startsWith(PROCESSING_PREFIX)) {
            return Optional.empty();
        }
        if (value.startsWith(SUCCESS_PREFIX)) {
            return Optional.of(value.substring(SUCCESS_PREFIX.length()));
        }
        // Read legacy raw values during rolling upgrades; new writes are prefixed.
        return Optional.of(value);
    }

    @Override
    public void markSuccess(Lease lease, String result, Duration ttl) {
        validate(lease, ttl);
        String processingValue = PROCESSING_PREFIX + lease.owner();
        String successValue = SUCCESS_PREFIX + (result == null ? "" : result);
        redisTemplate.execute(
            MARK_SUCCESS_SCRIPT,
            Collections.singletonList(lease.key()),
            processingValue,
            successValue,
            String.valueOf(ttl.toMillis()));
    }

    @Override
    public boolean release(Lease lease) {
        if (lease == null) {
            return false;
        }
        Long deleted = redisTemplate.execute(
            RELEASE_SCRIPT,
            Collections.singletonList(lease.key()),
            PROCESSING_PREFIX + lease.owner());
        return Long.valueOf(1L).equals(deleted);
    }

    private static void validate(Lease lease, Duration ttl) {
        if (lease == null) {
            throw new IllegalArgumentException("lease must not be null");
        }
        validate(lease.key(), ttl);
    }

    private static void validate(String key, Duration ttl) {
        validateKey(key);
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("idempotency ttl must be positive");
        }
    }

    private static void validateKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("idempotency key must not be blank");
        }
    }
}
