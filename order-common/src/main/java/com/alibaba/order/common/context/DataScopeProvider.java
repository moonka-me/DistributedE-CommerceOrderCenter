package com.alibaba.order.common.context;

import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.result.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.util.StringUtils;

@FunctionalInterface
public interface DataScopeProvider {
    String TENANT_HEADER = "X-Tenant-Id";
    String USER_HEADER = "X-User-Id";

    DataPermissionContext.Scope getScope(HttpServletRequest request);

    static DataScopeProvider fromHeaders() {
        return request -> DataPermissionContext.Scope.user(
            parsePositiveId(request.getHeader(TENANT_HEADER)),
            parsePositiveId(request.getHeader(USER_HEADER)));
    }

    static DataScopeProvider failClosed() {
        return request -> {
            throw new BusinessException(ErrorCode.UNAUTHORIZED,
                "trusted data scope provider is not configured");
        };
    }

    private static Long parsePositiveId(String value) {
        if (!StringUtils.hasText(value)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        try {
            long id = Long.parseLong(value.trim());
            if (id <= 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST);
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
    }
}
