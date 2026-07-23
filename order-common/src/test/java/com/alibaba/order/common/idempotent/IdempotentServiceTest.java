package com.alibaba.order.common.idempotent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdempotentServiceTest {
    private static final Duration TTL = Duration.ofMinutes(5);

    private InMemoryStore store;
    private IdempotentService idempotentService;

    @BeforeEach
    void setUp() {
        store = new InMemoryStore();
        idempotentService = new IdempotentService(store);
    }

    @Test
    void shouldAcquireOwnerLeaseAndRefuseDifferentOwnerRelease() {
        IdempotencyStore.Lease lease = idempotentService.tryAcquire("idem:key", TTL).orElseThrow();

        assertTrue(lease.owner() != null && !lease.owner().isBlank());
        assertTrue(idempotentService.tryAcquire("idem:key", TTL).isEmpty());
        assertFalse(idempotentService.release(new IdempotencyStore.Lease("idem:key", "other-owner")));
        assertTrue(idempotentService.release(lease));
    }

    @Test
    void shouldMarkSuccessOnlyForLeaseOwner() {
        IdempotencyStore.Lease lease = idempotentService.tryAcquire("idem:key", TTL).orElseThrow();

        idempotentService.markSuccess(new IdempotencyStore.Lease("idem:key", "other-owner"), "wrong", TTL);
        assertTrue(idempotentService.getResult("idem:key").isEmpty());

        idempotentService.markSuccess(lease, "ORD-1", TTL);
        assertEquals(Optional.of("ORD-1"), idempotentService.getResult("idem:key"));
        assertFalse(idempotentService.release(lease));
    }

    @Test
    void shouldReturnCachedSuccessWithoutReacquiringLease() {
        IdempotencyStore.Lease lease = idempotentService.tryAcquire("idem:key", TTL).orElseThrow();
        idempotentService.markSuccess(lease, "ORD-1", TTL);

        assertEquals(Optional.of("ORD-1"), idempotentService.getResult("idem:key"));
        assertTrue(idempotentService.tryAcquire("idem:key", TTL).isEmpty());
    }

    @Test
    @SuppressWarnings("deprecation")
    void shouldKeepLegacyLeaseAvailableWhenMarkSuccessFails() {
        assertTrue(idempotentService.acquire("idem:key", TTL));
        store.failMarkSuccess = true;

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
            () -> idempotentService.markSuccess("idem:key", "ORD-1", TTL));

        store.failMarkSuccess = false;
        idempotentService.releaseOnFailure("idem:key");

        assertTrue(idempotentService.tryAcquire("idem:key", TTL).isPresent());
    }

    @Test
    @SuppressWarnings("deprecation")
    void shouldNotLetExpiredLegacyCallerReleaseNewOwnerLease() throws Exception {
        ExecutorService oldCaller = Executors.newSingleThreadExecutor();
        ExecutorService newCaller = Executors.newSingleThreadExecutor();
        try {
            assertTrue(oldCaller.submit(() -> idempotentService.acquire("idem:key", TTL)).get());
            store.expire("idem:key");
            assertTrue(newCaller.submit(() -> idempotentService.acquire("idem:key", TTL)).get());

            Future<?> staleRelease = oldCaller.submit(() -> idempotentService.releaseOnFailure("idem:key"));
            staleRelease.get();

            assertTrue(idempotentService.tryAcquire("idem:key", TTL).isEmpty());
        } finally {
            newCaller.submit(() -> idempotentService.releaseOnFailure("idem:key")).get();
            oldCaller.shutdownNow();
            newCaller.shutdownNow();
        }
    }

    private static final class InMemoryStore implements IdempotencyStore {
        private final Map<String, Entry> values = new HashMap<>();
        private boolean failMarkSuccess;

        @Override
        public Optional<Lease> tryAcquire(String key, Duration ttl) {
            Entry existing = values.get(key);
            if (existing != null) {
                return Optional.empty();
            }
            Lease lease = new Lease(key, UUID.randomUUID().toString());
            values.put(key, new Entry(lease, null));
            return Optional.of(lease);
        }

        @Override
        public Optional<String> getResult(String key) {
            Entry entry = values.get(key);
            return entry == null || entry.result == null ? Optional.empty() : Optional.of(entry.result);
        }

        @Override
        public void markSuccess(Lease lease, String result, Duration ttl) {
            if (failMarkSuccess) {
                throw new IllegalStateException("store unavailable");
            }
            Entry entry = values.get(lease.key());
            if (entry != null && entry.lease.owner().equals(lease.owner())) {
                entry.result = result;
            }
        }

        @Override
        public boolean release(Lease lease) {
            Entry entry = values.get(lease.key());
            if (entry != null && entry.result == null && entry.lease.owner().equals(lease.owner())) {
                values.remove(lease.key());
                return true;
            }
            return false;
        }

        private void expire(String key) {
            values.remove(key);
        }

        private static final class Entry {
            private final Lease lease;
            private String result;

            private Entry(Lease lease, String result) {
                this.lease = lease;
                this.result = result;
            }
        }
    }
}
