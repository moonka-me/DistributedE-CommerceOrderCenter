package com.alibaba.order.common.context;

import lombok.Builder;
import lombok.Value;

public final class DataPermissionContext {
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

    private DataPermissionContext() {
    }

    public static void set(Scope scope) {
        CURRENT.set(scope);
    }

    public static Scope get() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }

    @Value
    @Builder
    public static class Scope {
        Long tenantId;
        Long userId;
        boolean ignoreDataPermission;
    }
}
