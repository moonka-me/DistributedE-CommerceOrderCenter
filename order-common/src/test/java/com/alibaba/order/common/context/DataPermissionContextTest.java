package com.alibaba.order.common.context;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DataPermissionContextTest {
    @Test
    void shouldStoreScopeInThreadLocal() {
        DataPermissionContext.Scope scope = DataPermissionContext.Scope.builder()
            .tenantId(1L)
            .userId(2L)
            .ignoreDataPermission(false)
            .build();

        DataPermissionContext.set(scope);

        assertEquals(1L, DataPermissionContext.get().getTenantId());
        assertEquals(2L, DataPermissionContext.get().getUserId());

        DataPermissionContext.clear();
        assertNull(DataPermissionContext.get());
    }
}
