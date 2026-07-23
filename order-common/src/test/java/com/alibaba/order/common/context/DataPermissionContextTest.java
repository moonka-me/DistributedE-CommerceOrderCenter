package com.alibaba.order.common.context;

import com.alibaba.order.common.config.DataPermissionMybatisConfig;
import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.result.ErrorCode;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.schema.Table;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DataPermissionContextTest {
    @AfterEach
    void clearContext() {
        DataPermissionContext.clear();
    }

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

    @Test
    void shouldFailClosedWhenScopeIsMissing() {
        BusinessException exception = assertThrows(BusinessException.class, DataPermissionContext::require);

        assertEquals(ErrorCode.UNAUTHORIZED, exception.getErrorCode());
    }

    @Test
    void shouldCreateSystemScopeOnlyThroughExplicitCodeApi() {
        DataPermissionContext.Scope scope = DataPermissionContext.Scope.system("scheduled-order-repair");

        assertTrue(scope.isSystemScope());
        assertTrue(scope.isIgnoreDataPermission());
        assertEquals("scheduled-order-repair", scope.getAuditReason());
        assertNull(scope.getTenantId());
        assertNull(scope.getUserId());
    }

    @Test
    void shouldCreateRegularScopeWithoutPermissionBypass() {
        DataPermissionContext.Scope scope = DataPermissionContext.Scope.user(1L, 2L);

        assertFalse(scope.isSystemScope());
        assertFalse(scope.isIgnoreDataPermission());
        assertNotNull(scope.getTenantId());
        assertNotNull(scope.getUserId());
    }

    @Test
    void shouldRejectBuilderAttemptsToCreateUnauditedBypassScope() {
        assertThrows(IllegalArgumentException.class, () -> DataPermissionContext.Scope.builder()
            .tenantId(1L)
            .userId(2L)
            .ignoreDataPermission(true)
            .build());

        assertThrows(IllegalArgumentException.class, () -> DataPermissionContext.Scope.builder()
            .systemScope(true)
            .ignoreDataPermission(true)
            .build());
    }

    @Test
    void shouldInstallTenantAndUserInterceptorsForDirectMapperCalls() {
        MybatisPlusInterceptor interceptor = new DataPermissionMybatisConfig().orderDataPermissionInterceptor();
        TenantLineInnerInterceptor tenant = assertInstanceOf(
            TenantLineInnerInterceptor.class, interceptor.getInterceptors().get(0));
        DataPermissionInterceptor user = assertInstanceOf(
            DataPermissionInterceptor.class, interceptor.getInterceptors().get(1));
        DataPermissionContext.set(DataPermissionContext.Scope.user(7L, 9L));
        Table table = new Table("orders");

        Expression tenantExpression = tenant.buildTableExpression(table, null, "OrderMapper.selectList");
        Expression userExpression = user.buildTableExpression(table, null, "OrderMapper.selectList");

        assertEquals("orders.tenant_id = 7", tenantExpression.toString());
        assertEquals("orders.user_id = 9", userExpression.toString());
    }

    @Test
    void shouldFailClosedWhenMapperInterceptorHasNoScope() {
        MybatisPlusInterceptor interceptor = new DataPermissionMybatisConfig().orderDataPermissionInterceptor();
        TenantLineInnerInterceptor tenant = (TenantLineInnerInterceptor) interceptor.getInterceptors().get(0);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> tenant.buildTableExpression(new Table("orders"), null, "OrderMapper.selectList"));

        assertEquals(ErrorCode.UNAUTHORIZED, exception.getErrorCode());
    }

    @Test
    void shouldDecorateAnExistingMybatisPlusInterceptor() {
        MybatisPlusInterceptor existing = new MybatisPlusInterceptor();
        existing.addInnerInterceptor(new PaginationInnerInterceptor());

        new DataPermissionMybatisConfig()
            .orderDataPermissionInterceptorPostProcessor()
            .postProcessAfterInitialization(existing, "existingInterceptor");

        assertInstanceOf(TenantLineInnerInterceptor.class, existing.getInterceptors().get(0));
        assertInstanceOf(DataPermissionInterceptor.class, existing.getInterceptors().get(1));
        assertInstanceOf(PaginationInnerInterceptor.class, existing.getInterceptors().get(2));
    }
}
