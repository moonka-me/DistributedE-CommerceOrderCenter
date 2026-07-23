package com.alibaba.order.common.context;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.alibaba.order.common.exception.BusinessException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class DataPermissionFilter extends OncePerRequestFilter {
    private final DataScopeProvider dataScopeProvider;
    private final HandlerExceptionResolver exceptionResolver;

    public DataPermissionFilter(DataScopeProvider dataScopeProvider) {
        this(dataScopeProvider, null);
    }

    public DataPermissionFilter(DataScopeProvider dataScopeProvider, HandlerExceptionResolver exceptionResolver) {
        this.dataScopeProvider = dataScopeProvider;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {
        try {
            DataPermissionContext.set(dataScopeProvider.getScope(request));
            filterChain.doFilter(request, response);
        } catch (BusinessException exception) {
            if (exceptionResolver == null) {
                throw exception;
            }
            exceptionResolver.resolveException(request, response, null, exception);
        } finally {
            DataPermissionContext.clear();
        }
    }
}
