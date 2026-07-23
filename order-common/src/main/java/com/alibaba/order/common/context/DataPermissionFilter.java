package com.alibaba.order.common.context;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class DataPermissionFilter extends OncePerRequestFilter {
    private static final String TENANT_HEADER = "X-Tenant-Id";
    private static final String USER_HEADER = "X-User-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {
        try {
            DataPermissionContext.set(DataPermissionContext.Scope.builder()
                .tenantId(parseLong(request.getHeader(TENANT_HEADER)))
                .userId(parseLong(request.getHeader(USER_HEADER)))
                .ignoreDataPermission(false)
                .build());
            filterChain.doFilter(request, response);
        } finally {
            DataPermissionContext.clear();
        }
    }

    private Long parseLong(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return Long.valueOf(value);
    }
}
