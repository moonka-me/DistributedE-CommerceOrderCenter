package com.alibaba.order.common.base;

import com.alibaba.order.common.context.DataPermissionContext;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import java.util.List;

public abstract class BaseService<T> {
    protected abstract BaseMapper<T> mapper();

    protected abstract String idColumn();

    protected QueryWrapper<T> query() {
        QueryWrapper<T> wrapper = new QueryWrapper<>();
        applyDataPermission(wrapper);
        return wrapper;
    }

    public T getById(Long id) {
        return mapper().selectOne(query().eq(idColumn(), id).last("LIMIT 1"));
    }

    public List<T> list() {
        return mapper().selectList(query());
    }

    public long count() {
        return mapper().selectCount(query());
    }

    public PageResult<T> page(PageQuery pageQuery) {
        long pageNo = Math.max(1, pageQuery.getPageNo());
        long pageSize = Math.min(200, Math.max(1, pageQuery.getPageSize()));
        IPage<T> page = mapper().selectPage(Page.of(pageNo, pageSize), query());
        return PageResult.of(page.getRecords(), page.getTotal(), page.getCurrent(), page.getSize());
    }

    protected void applyDataPermission(QueryWrapper<T> wrapper) {
        DataPermissionContext.Scope scope = DataPermissionContext.require();
        if (scope.isSystemScope()) {
            return;
        }
        if (scope.getTenantId() != null) {
            wrapper.eq("tenant_id", scope.getTenantId());
        }
        if (scope.getUserId() != null) {
            wrapper.eq("user_id", scope.getUserId());
        }
    }
}
