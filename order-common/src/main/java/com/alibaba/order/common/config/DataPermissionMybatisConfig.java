package com.alibaba.order.common.config;

import com.alibaba.order.common.context.DataPermissionContext;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.MultiDataPermissionHandler;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import org.apache.ibatis.session.SqlSessionFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@AutoConfiguration
@ConditionalOnClass({MybatisPlusInterceptor.class, SqlSessionFactory.class})
public class DataPermissionMybatisConfig {
    public static final Set<String> DEFAULT_TENANT_OWNED_TABLES = Set.of(
        "orders", "t_order", "t_order_item", "t_order_log", "t_order_archive", "t_local_msg",
        "t_inventory_reservation", "t_user_coupon", "t_coupon_lock");
    public static final Set<String> DEFAULT_USER_OWNED_TABLES = Set.of(
        "orders", "t_order", "t_order_item", "t_order_log", "t_order_archive",
        "t_user_coupon", "t_coupon_lock");

    private final Set<String> tenantOwnedTables;
    private final Set<String> userOwnedTables;

    public DataPermissionMybatisConfig() {
        this(DEFAULT_TENANT_OWNED_TABLES, DEFAULT_USER_OWNED_TABLES);
    }

    public DataPermissionMybatisConfig(Set<String> tenantOwnedTables, Set<String> userOwnedTables) {
        this.tenantOwnedTables = normalize(tenantOwnedTables);
        this.userOwnedTables = normalize(userOwnedTables);
    }

    @Bean
    @ConditionalOnBean(SqlSessionFactory.class)
    @ConditionalOnMissingBean(MybatisPlusInterceptor.class)
    public MybatisPlusInterceptor orderDataPermissionInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        addSecurityInterceptors(interceptor);
        return interceptor;
    }

    @Bean
    public BeanPostProcessor orderDataPermissionInterceptorPostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof MybatisPlusInterceptor interceptor) {
                    addSecurityInterceptors(interceptor);
                }
                return bean;
            }
        };
    }

    private void addSecurityInterceptors(MybatisPlusInterceptor interceptor) {
        List<InnerInterceptor> configured = new ArrayList<>(interceptor.getInterceptors());
        boolean hasTenantInterceptor = configured.stream()
            .anyMatch(QualifiedTenantInterceptor.class::isInstance);
        if (!hasTenantInterceptor) {
            configured.add(0, new QualifiedTenantInterceptor(new TenantScopeHandler()));
        }
        boolean hasUserInterceptor = configured.stream()
            .anyMatch(QualifiedDataPermissionInterceptor.class::isInstance);
        if (!hasUserInterceptor) {
            int tenantIndex = indexOf(configured, QualifiedTenantInterceptor.class);
            configured.add(tenantIndex + 1,
                new QualifiedDataPermissionInterceptor(new UserScopeHandler()));
        }
        interceptor.setInterceptors(configured);
    }

    private static int indexOf(List<InnerInterceptor> interceptors,
                               Class<? extends InnerInterceptor> type) {
        for (int index = 0; index < interceptors.size(); index++) {
            if (type.isInstance(interceptors.get(index))) {
                return index;
            }
        }
        return -1;
    }

    private static Set<String> normalize(Set<String> tables) {
        return tables.stream()
            .map(table -> table.toLowerCase(Locale.ROOT))
            .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private boolean owns(Set<String> tables, String tableName) {
        return tableName != null && tables.contains(tableName.toLowerCase(Locale.ROOT));
    }

    private static Expression equalsScopeColumn(Table table, String column, long value) {
        return new EqualsTo(new Column(tableReference(table), column), new LongValue(value));
    }

    private static Table tableReference(Table table) {
        String qualifier = table.getAlias() == null ? table.getName() : table.getAlias().getName();
        return new Table(qualifier);
    }

    private final class TenantScopeHandler implements TenantLineHandler {
        @Override
        public Expression getTenantId() {
            return new LongValue(DataPermissionContext.require().getTenantId());
        }

        @Override
        public boolean ignoreTable(String tableName) {
            DataPermissionContext.Scope scope = DataPermissionContext.require();
            return scope.isSystemScope() || !owns(tenantOwnedTables, tableName);
        }
    }

    private static final class QualifiedTenantInterceptor extends TenantLineInnerInterceptor {
        private QualifiedTenantInterceptor(TenantLineHandler tenantLineHandler) {
            super(tenantLineHandler);
        }

        @Override
        public Expression buildTableExpression(Table table, Expression where, String whereSegment) {
            if (getTenantLineHandler().ignoreTable(table.getName())) {
                return null;
            }
            return equalsScopeColumn(table, getTenantLineHandler().getTenantIdColumn(),
                ((LongValue) getTenantLineHandler().getTenantId()).getValue());
        }
    }

    private static final class QualifiedDataPermissionInterceptor extends DataPermissionInterceptor {
        private QualifiedDataPermissionInterceptor(MultiDataPermissionHandler handler) {
            super(handler);
        }
    }

    private final class UserScopeHandler implements MultiDataPermissionHandler {
        @Override
        public Expression getSqlSegment(Table table, Expression where, String mappedStatementId) {
            DataPermissionContext.Scope scope = DataPermissionContext.require();
            if (scope.isSystemScope() || !owns(userOwnedTables, table.getName())) {
                return null;
            }
            return equalsScopeColumn(table, "user_id", scope.getUserId());
        }
    }
}
