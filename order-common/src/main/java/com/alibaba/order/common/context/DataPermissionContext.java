package com.alibaba.order.common.context;

import lombok.Value;

import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.result.ErrorCode;

import java.util.Objects;

public final class DataPermissionContext {
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

    private DataPermissionContext() {
    }

    public static void set(Scope scope) {
        CURRENT.set(Objects.requireNonNull(scope, "scope must not be null"));
    }

    public static Scope get() {
        return CURRENT.get();
    }

    public static Scope require() {
        Scope scope = CURRENT.get();
        if (scope == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return scope;
    }

    public static void clear() {
        CURRENT.remove();
    }

    @Value
    public static class Scope {
        private final Long tenantId;
        private final Long userId;
        private final boolean ignoreDataPermission;
        private final boolean systemScope;
        private final String auditReason;

        private Scope(Long tenantId, Long userId, boolean ignoreDataPermission,
                      boolean systemScope, String auditReason) {
            this.tenantId = tenantId;
            this.userId = userId;
            this.ignoreDataPermission = ignoreDataPermission;
            this.systemScope = systemScope;
            this.auditReason = auditReason;
        }

        public static Builder builder() {
            return new Builder();
        }

        public static Scope user(Long tenantId, Long userId) {
            if (tenantId == null || tenantId <= 0 || userId == null || userId <= 0) {
                throw new IllegalArgumentException("tenantId and userId must be positive");
            }
            return new Scope(tenantId, userId, false, false, null);
        }

        public static Scope system(String reason) {
            if (reason == null || reason.isBlank()) {
                throw new IllegalArgumentException("system scope requires an audit reason");
            }
            return new Scope(null, null, true, true, reason.trim());
        }

        public static final class Builder {
            private Long tenantId;
            private Long userId;
            private boolean ignoreDataPermission;
            private boolean systemScope;
            private String auditReason;

            public Builder tenantId(Long tenantId) {
                this.tenantId = tenantId;
                return this;
            }

            public Builder userId(Long userId) {
                this.userId = userId;
                return this;
            }

            public Builder ignoreDataPermission(boolean ignoreDataPermission) {
                this.ignoreDataPermission = ignoreDataPermission;
                return this;
            }

            public Builder systemScope(boolean systemScope) {
                this.systemScope = systemScope;
                return this;
            }

            public Builder auditReason(String auditReason) {
                this.auditReason = auditReason;
                return this;
            }

            public Scope build() {
                if (ignoreDataPermission || systemScope || auditReason != null) {
                    throw new IllegalArgumentException(
                        "bypass scope must be created with Scope.system(reason)");
                }
                return Scope.user(tenantId, userId);
            }
        }
    }
}
