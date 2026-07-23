package com.alibaba.order.common.idempotent;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Optional;

@RequiredArgsConstructor
public class IdempotentService {
    private static final String PROCESSING = "PROCESSING";

    private final StringRedisTemplate redisTemplate;

    public boolean acquire(String key, Duration ttl) {
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(key, PROCESSING, ttl);
        return Boolean.TRUE.equals(locked);
    }

    public Optional<String> getResult(String key) {
        String value = redisTemplate.opsForValue().get(key);
        if (value == null || PROCESSING.equals(value)) {
            return Optional.empty();
        }
        return Optional.of(value);
    }

    public void markSuccess(String key, String result, Duration ttl) {
        redisTemplate.opsForValue().set(key, result, ttl);
    }

    public void releaseOnFailure(String key) {
        redisTemplate.delete(key);
    }
}
