package com.alibaba.order.common.idempotent;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisIdempotencyStoreTest {
    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
    private final RedisIdempotencyStore store = new RedisIdempotencyStore(redisTemplate);

    @Test
    void shouldNotExposeLegacyProcessingMarkerAsSuccessResult() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("idem:key")).thenReturn("PROCESSING");

        assertEquals(Optional.empty(), store.getResult("idem:key"));
    }

    @Test
    void shouldAcquireWithGeneratedOwnerToken() {
        Duration ttl = Duration.ofMinutes(5);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq("idem:key"), startsWith("PROCESSING:"), eq(ttl)))
            .thenReturn(true);

        IdempotencyStore.Lease lease = store.tryAcquire("idem:key", ttl).orElseThrow();

        assertTrue(lease.owner() != null && !lease.owner().isBlank());
        verify(valueOperations).setIfAbsent("idem:key", "PROCESSING:" + lease.owner(), ttl);
    }
}
