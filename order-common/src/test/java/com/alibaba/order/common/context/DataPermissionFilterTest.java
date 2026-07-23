package com.alibaba.order.common.context;

import com.alibaba.order.common.config.TraceIdFilter;
import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.result.ErrorCode;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DataPermissionFilterTest {
    private final DataScopeProvider headerProvider = DataScopeProvider.fromHeaders();

    @AfterEach
    void clearThreadState() {
        DataPermissionContext.clear();
        MDC.remove(TraceIdFilter.MDC_KEY);
    }

    @Test
    void shouldRejectMissingTenantOrUserScopeAsUnauthorized() {
        DataPermissionFilter filter = new DataPermissionFilter(headerProvider);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/orders");
        request.addHeader("X-Tenant-Id", "11");

        BusinessException exception = assertThrows(BusinessException.class,
            () -> filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain()));

        assertEquals(ErrorCode.UNAUTHORIZED, exception.getErrorCode());
        assertNull(DataPermissionContext.get());
    }

    @Test
    void shouldRejectMalformedScopeAsBadRequest() {
        DataPermissionFilter filter = new DataPermissionFilter(headerProvider);
        MockHttpServletRequest request = scopedRequest();
        request.removeHeader("X-Tenant-Id");
        request.addHeader("X-Tenant-Id", "not-a-number");

        BusinessException exception = assertThrows(BusinessException.class,
            () -> filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain()));

        assertEquals(ErrorCode.BAD_REQUEST, exception.getErrorCode());
        assertNull(DataPermissionContext.get());
    }

    @Test
    void shouldNeverTrustClientIgnoreDataPermissionHeader() throws ServletException, IOException {
        DataPermissionFilter filter = new DataPermissionFilter(headerProvider);
        MockHttpServletRequest request = scopedRequest();
        request.addHeader("X-Ignore-Data-Permission", "true");
        AtomicReference<DataPermissionContext.Scope> observed = new AtomicReference<>();

        filter.doFilter(request, new MockHttpServletResponse(),
            (servletRequest, servletResponse) -> observed.set(DataPermissionContext.require()));

        assertNotNull(observed.get());
        assertFalse(observed.get().isIgnoreDataPermission());
        assertFalse(observed.get().isSystemScope());
    }

    @Test
    void shouldClearScopeAndTraceIdWhenDownstreamFails() {
        TraceIdFilter traceIdFilter = new TraceIdFilter();
        DataPermissionFilter dataPermissionFilter = new DataPermissionFilter(headerProvider);
        MockHttpServletRequest request = scopedRequest();
        request.addHeader(TraceIdFilter.TRACE_ID_HEADER, "trace-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> observedTraceId = new AtomicReference<>();

        ServletException exception = assertThrows(ServletException.class,
            () -> traceIdFilter.doFilter(request, response,
                (servletRequest, servletResponse) -> dataPermissionFilter.doFilter(
                    servletRequest,
                    servletResponse,
                    (ignoredRequest, ignoredResponse) -> {
                        assertNotNull(DataPermissionContext.require());
                        observedTraceId.set(MDC.get(TraceIdFilter.MDC_KEY));
                        throw new ServletException("downstream failure", new IllegalStateException("boom"));
                    }))) ;

        assertInstanceOf(IllegalStateException.class, exception.getCause());
        assertEquals("trace-123", observedTraceId.get());
        assertEquals("trace-123", response.getHeader(TraceIdFilter.TRACE_ID_HEADER));
        assertNull(DataPermissionContext.get());
        assertNull(MDC.get(TraceIdFilter.MDC_KEY));
    }

    @Test
    void shouldGenerateTraceIdWhenIncomingValueIsInvalid() throws ServletException, IOException {
        TraceIdFilter filter = new TraceIdFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/orders");
        request.addHeader(TraceIdFilter.TRACE_ID_HEADER, "invalid trace id with spaces");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> observed = new AtomicReference<>();

        filter.doFilter(request, response,
            (servletRequest, servletResponse) -> observed.set(MDC.get(TraceIdFilter.MDC_KEY)));

        assertNotNull(observed.get());
        assertFalse(observed.get().contains(" "));
        assertEquals(observed.get(), response.getHeader(TraceIdFilter.TRACE_ID_HEADER));
        assertNull(MDC.get(TraceIdFilter.MDC_KEY));
    }

    private MockHttpServletRequest scopedRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/orders");
        request.addHeader("X-Tenant-Id", "11");
        request.addHeader("X-User-Id", "22");
        return request;
    }
}
