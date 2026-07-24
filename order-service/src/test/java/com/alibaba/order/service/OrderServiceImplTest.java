package com.alibaba.order.service;

import com.alibaba.order.common.constant.OrderStatus;
import com.alibaba.order.common.context.DataPermissionContext;
import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.statemachine.OrderStateMachine;
import com.alibaba.order.common.util.SnowflakeIdGenerator;
import com.alibaba.order.dto.CreateOrderItemRequest;
import com.alibaba.order.dto.CreateOrderRequest;
import com.alibaba.order.dto.PayOrderRequest;
import com.alibaba.order.dto.RefundOrderRequest;
import com.alibaba.order.entity.Order;
import com.alibaba.order.entity.OrderLog;
import com.alibaba.order.extension.biz.DefaultOrderBizStrategy;
import com.alibaba.order.extension.event.OrderEventHandler;
import com.alibaba.order.manager.CouponManager;
import com.alibaba.order.manager.InventoryManager;
import com.alibaba.order.manager.LocalReliableMessageSender;
import com.alibaba.order.mapper.OrderItemMapper;
import com.alibaba.order.mapper.OrderLogMapper;
import com.alibaba.order.mapper.OrderMapper;
import com.alibaba.order.service.impl.OrderServiceImpl;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderServiceImplTest {
    private final OrderMapper orderMapper = mock(OrderMapper.class);
    private final OrderItemMapper orderItemMapper = mock(OrderItemMapper.class);
    private final OrderLogMapper orderLogMapper = mock(OrderLogMapper.class);
    private final InventoryManager inventoryManager = mock(InventoryManager.class);
    private final CouponManager couponManager = mock(CouponManager.class);
    private final OrderEventHandler eventHandler = mock(OrderEventHandler.class);
    private final AtomicLong id = new AtomicLong(100);

    private OrderService orderService;
    private Order persistedOrder;

    @BeforeEach
    void setUp() {
        DataPermissionContext.set(DataPermissionContext.Scope.user(7L, 10L));
        when(eventHandler.supports(any())).thenReturn(true);
        doAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setOrderId(id.incrementAndGet());
            persistedOrder = order;
            return 1;
        }).when(orderMapper).insert(any(Order.class));
        when(orderMapper.selectOne(any())).thenAnswer(invocation -> persistedOrder);
        when(orderMapper.transition(anyLong(), anyString(), anyInt(), anyInt(), anyInt(),
            any(LocalDateTime.class))).thenAnswer(invocation -> {
            Long tenantId = invocation.getArgument(0);
            String orderNo = invocation.getArgument(1);
            Integer currentStatus = invocation.getArgument(2);
            Integer expectedVersion = invocation.getArgument(4);
            if (persistedOrder == null || !persistedOrder.getOrderNo().equals(orderNo)
                || !persistedOrder.getTenantId().equals(tenantId)
                || !persistedOrder.getStatus().equals(currentStatus)
                || !persistedOrder.getVersion().equals(expectedVersion)) {
                return 0;
            }
            return 1;
        });

        orderService = new OrderServiceImpl(
            orderMapper,
            orderItemMapper,
            orderLogMapper,
            inventoryManager,
            couponManager,
            new MemoryIdempotentService(),
            new OrderStateMachine(),
            new SnowflakeIdGenerator(1, 1),
            List.of(new DefaultOrderBizStrategy()),
            List.of(eventHandler)
        );
    }

    @AfterEach
    void tearDown() {
        DataPermissionContext.clear();
    }

    @Test
    void shouldRunCreatePayRefundFlowThroughStateMachine() {
        Order order = orderService.createOrder(createRequest("REQ-CREATE-1"));
        assertEquals(OrderStatus.PENDING.getCode(), order.getStatus());

        PayOrderRequest payRequest = new PayOrderRequest();
        payRequest.setPaymentNo("PAY-1");
        payRequest.setPaymentAmount(new BigDecimal("20.00"));
        payRequest.setRequestId("REQ-PAY-1");
        orderService.paySuccess(order.getOrderNo(), payRequest);
        assertEquals(OrderStatus.PAID.getCode(), persistedOrder.getStatus());

        RefundOrderRequest apply = refundRequest("REF-1", "REQ-REF-APPLY-1");
        orderService.applyRefund(order.getOrderNo(), apply);
        assertEquals(OrderStatus.REFUNDING.getCode(), persistedOrder.getStatus());

        RefundOrderRequest success = refundRequest("REF-1", "REQ-REF-SUCCESS-1");
        orderService.refundSuccess(order.getOrderNo(), success);
        assertEquals(OrderStatus.REFUNDED.getCode(), persistedOrder.getStatus());

        ArgumentCaptor<OrderLog> logCaptor = ArgumentCaptor.forClass(OrderLog.class);
        verify(orderLogMapper, org.mockito.Mockito.times(4)).insert(logCaptor.capture());
        assertEquals(List.of("CREATE", "PAY_SUCCESS", "REFUND_APPLY", "REFUND_SUCCESS"),
            logCaptor.getAllValues().stream().map(OrderLog::getEvent).toList());
        verify(eventHandler, org.mockito.Mockito.times(4)).handle(any());
    }

    @Test
    void shouldReturnExistingOrderForDuplicateCreateRequest() {
        Order first = orderService.createOrder(createRequest("REQ-CREATE-DUP"));
        Order second = orderService.createOrder(createRequest("REQ-CREATE-DUP"));

        assertEquals(first.getOrderNo(), second.getOrderNo());
        verify(orderMapper, org.mockito.Mockito.times(1)).insert(any(Order.class));
    }

    @Test
    void shouldSkipCouponManagerWhenNoCouponIsSelected() {
        orderService.createOrder(createRequest("REQ-NO-COUPON"));

        verify(couponManager, never()).lockCoupon(anyString(), anyLong());
    }

    @Test
    void shouldRejectStaleStatusUpdateWithoutSideEffects() {
        Order order = orderService.createOrder(createRequest("REQ-CREATE-CONFLICT"));
        when(orderMapper.transition(anyLong(), anyString(), anyInt(), anyInt(), anyInt(),
            any(LocalDateTime.class))).thenReturn(0);

        PayOrderRequest payRequest = new PayOrderRequest();
        payRequest.setPaymentNo("PAY-CONFLICT");
        payRequest.setPaymentAmount(new BigDecimal("20.00"));
        payRequest.setRequestId("REQ-PAY-CONFLICT");

        assertThrows(BusinessException.class, () -> orderService.paySuccess(order.getOrderNo(), payRequest));
        assertEquals(OrderStatus.PENDING.getCode(), persistedOrder.getStatus());
        verify(orderLogMapper, org.mockito.Mockito.times(1)).insert(any(OrderLog.class));
        verify(eventHandler, org.mockito.Mockito.times(1)).handle(any());
        verify(inventoryManager, never()).release(any(), any());
    }

    @Test
    void shouldApplyDataPermissionWhenQueryingByOrderNo() {
        try {
            DataPermissionContext.set(DataPermissionContext.Scope.builder()
                .tenantId(7L)
                .userId(10L)
                .ignoreDataPermission(false)
                .build());

            orderService.getOrderByOrderNo("ORD-DATA-PERMISSION");

            @SuppressWarnings("unchecked")
            ArgumentCaptor<QueryWrapper<Order>> wrapperCaptor =
                ArgumentCaptor.forClass((Class<QueryWrapper<Order>>) (Class<?>) QueryWrapper.class);
            verify(orderMapper).selectOne(wrapperCaptor.capture());
            String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
            assertTrue(sqlSegment.contains("tenant_id"));
            assertTrue(sqlSegment.contains("user_id"));
        } finally {
            DataPermissionContext.clear();
        }
    }

    @Test
    void shouldApplyDataPermissionWhenQueryingById() {
        try {
            DataPermissionContext.set(DataPermissionContext.Scope.builder()
                .tenantId(7L)
                .userId(10L)
                .ignoreDataPermission(false)
                .build());

            orderService.getOrderById(101L);

            @SuppressWarnings("unchecked")
            ArgumentCaptor<QueryWrapper<Order>> wrapperCaptor =
                ArgumentCaptor.forClass((Class<QueryWrapper<Order>>) (Class<?>) QueryWrapper.class);
            verify(orderMapper).selectOne(wrapperCaptor.capture());
            String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
            assertTrue(sqlSegment.contains("tenant_id"));
            assertTrue(sqlSegment.contains("user_id"));
            assertTrue(sqlSegment.contains("order_id"));
        } finally {
            DataPermissionContext.clear();
        }
    }

    private CreateOrderRequest createRequest(String requestId) {
        CreateOrderRequest request = new CreateOrderRequest();
        request.setChannel("MINI_APP");
        CreateOrderItemRequest item = new CreateOrderItemRequest();
        item.setProductId(1001L);
        item.setProductName("Test Product");
        item.setQuantity(2);
        item.setSalePrice(new BigDecimal("10.00"));
        request.setItems(List.of(item));
        request.setAddress("test address");
        request.setRequestId(requestId);
        return request;
    }

    private RefundOrderRequest refundRequest(String refundNo, String requestId) {
        RefundOrderRequest request = new RefundOrderRequest();
        request.setRefundNo(refundNo);
        request.setRefundAmount(new BigDecimal("20.00"));
        request.setRequestId(requestId);
        request.setReason("test refund");
        return request;
    }
}
