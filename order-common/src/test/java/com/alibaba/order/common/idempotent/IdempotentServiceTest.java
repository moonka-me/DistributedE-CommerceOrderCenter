package com.alibaba.order.common.idempotent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IdempotentServiceTest {
    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
    private final Duration ttl = Duration.ofMinutes(5);

    private IdempotentService idempotentService;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        idempotentService = new IdempotentService(redisTemplate);
    }

    @Test
    void shouldAcquireOnlyWhenRedisSetIfAbsentSucceeds() {
        when(valueOperations.setIfAbsent("idem:key", "PROCESSING", ttl))
            .thenReturn(true)
            .thenReturn(false);

        assertTrue(idempotentService.acquire("idem:key", ttl));
        assertFalse(idempotentService.acquire("idem:key", ttl));
    }

    @Test
    void shouldReturnEmptyWhenNoResultOrStillProcessing() {
        when(valueOperations.get("idem:key"))
            .thenReturn(null)
            .thenReturn("PROCESSING");

        assertTrue(idempotentService.getResult("idem:key").isEmpty());
        assertTrue(idempotentService.getResult("idem:key").isEmpty());
    }

    @Test
    void shouldReturnStoredResultAfterSuccess() {
        when(valueOperations.get("idem:key")).thenReturn("ORD-1");

        Optional<String> result = idempotentService.getResult("idem:key");

        assertTrue(result.isPresent());
        assertEquals("ORD-1", result.get());
    }

    @Test
    void shouldStoreSuccessResultAndReleaseFailedKey() {
        idempotentService.markSuccess("idem:key", "ORD-1", ttl);
        idempotentService.releaseOnFailure("idem:key");

        verify(valueOperations).set("idem:key", "ORD-1", ttl);
        verify(redisTemplate).delete("idem:key");
    }
}
