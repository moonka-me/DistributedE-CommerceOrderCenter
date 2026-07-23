package com.alibaba.order.service.impl;

import com.alibaba.order.common.base.BaseService;
import com.alibaba.order.common.base.OrderTx;
import com.alibaba.order.common.base.PageQuery;
import com.alibaba.order.common.base.PageResult;
import com.alibaba.order.common.constant.OrderStatus;
import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.idempotent.IdempotentService;
import com.alibaba.order.common.idempotent.IdempotencyStore;
import com.alibaba.order.common.message.MessageType;
import com.alibaba.order.common.statemachine.OrderEvent;
import com.alibaba.order.common.statemachine.OrderStateMachine;
import com.alibaba.order.common.util.SnowflakeIdGenerator;
import com.alibaba.order.dto.CreateOrderRequest;
import com.alibaba.order.dto.PayOrderRequest;
import com.alibaba.order.dto.RefundOrderRequest;
import com.alibaba.order.entity.Order;
import com.alibaba.order.entity.OrderItem;
import com.alibaba.order.entity.OrderLog;
import com.alibaba.order.extension.biz.OrderBizStrategy;
import com.alibaba.order.extension.biz.OrderCreateContext;
import com.alibaba.order.extension.event.OrderDomainEvent;
import com.alibaba.order.extension.event.OrderEventHandler;
import com.alibaba.order.manager.CouponManager;
import com.alibaba.order.manager.InventoryManager;
import com.alibaba.order.mapper.OrderItemMapper;
import com.alibaba.order.mapper.OrderLogMapper;
import com.alibaba.order.mapper.OrderMapper;
import com.alibaba.order.service.OrderService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl extends BaseService<Order> implements OrderService {
    private static final String CREATE_IDEMPOTENT_PREFIX = "idem:order:create:";
    private static final String PAY_IDEMPOTENT_PREFIX = "idem:order:pay:";
    private static final String CANCEL_IDEMPOTENT_PREFIX = "idem:order:cancel:";
    private static final String REFUND_APPLY_IDEMPOTENT_PREFIX = "idem:order:refund:apply:";
    private static final String REFUND_SUCCESS_IDEMPOTENT_PREFIX = "idem:order:refund:success:";
    private static final Duration IDEMPOTENT_TTL = Duration.ofHours(24);

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final OrderLogMapper orderLogMapper;
    private final InventoryManager inventoryManager;
    private final CouponManager couponManager;
    private final IdempotentService idempotentService;
    private final OrderStateMachine orderStateMachine;
    private final SnowflakeIdGenerator idGenerator;
    private final List<OrderBizStrategy> orderBizStrategies;
    private final List<OrderEventHandler> orderEventHandlers;

    @Override
    protected BaseMapper<Order> mapper() {
        return orderMapper;
    }

    @Override
    protected String idColumn() {
        return "order_id";
    }

    @Override
    @OrderTx
    public Order createOrder(CreateOrderRequest request) {
        String idempotentKey = CREATE_IDEMPOTENT_PREFIX + request.getRequestId();
        return idempotentService.getResult(idempotentKey)
            .map(this::getOrderByOrderNo)
            .orElseGet(() -> doCreateOrder(idempotentKey, request));
    }

    private Order doCreateOrder(String idempotentKey, CreateOrderRequest request) {
        Optional<IdempotencyStore.Lease> acquiredLease = idempotentService.tryAcquire(idempotentKey, IDEMPOTENT_TTL);
        if (acquiredLease.isEmpty()) {
            return idempotentService.getResult(idempotentKey)
                .map(this::getOrderByOrderNo)
                .orElseThrow(() -> new BusinessException("Order creation is processing, please retry later"));
        }
        IdempotencyStore.Lease lease = acquiredLease.orElseThrow();

        try {
            String orderNo = "ORD" + idGenerator.nextId();
            Order order = buildOrder(orderNo, request);
            OrderCreateContext createContext = OrderCreateContext.builder()
                .request(request)
                .order(order)
                .build();
            OrderBizStrategy strategy = resolveStrategy(createContext);
            strategy.beforeCreate(createContext);

            inventoryManager.deduct(request.getProductId(), request.getQuantity());
            couponManager.lockCoupon(orderNo, request.getUserId());
            orderMapper.insert(order);
            orderItemMapper.insert(buildOrderItem(order, request));
            appendLog(orderNo, null, OrderStatus.PENDING, "CREATE", "SYSTEM", null, "order created");

            publishEvent(MessageType.ORDER_CREATED, orderNo, order, Map.of(
                "orderNo", orderNo,
                "userId", request.getUserId(),
                "payAmount", request.getTotalAmount()
            ));
            strategy.afterCreated(createContext);

            idempotentService.markSuccess(lease, orderNo, IDEMPOTENT_TTL);
            log.info("Order created: orderNo={}, userId={}", orderNo, request.getUserId());
            return order;
        } catch (RuntimeException ex) {
            idempotentService.release(lease);
            throw ex;
        }
    }

    @Override
    public Order getOrderByOrderNo(String orderNo) {
        QueryWrapper<Order> wrapper = query()
            .eq("order_no", orderNo)
            .eq("deleted", 0)
            .last("LIMIT 1");
        return orderMapper.selectOne(wrapper);
    }

    @Override
    public Order getOrderById(Long orderId) {
        return getById(orderId);
    }

    @Override
    public PageResult<Order> pageOrders(PageQuery pageQuery) {
        return page(pageQuery);
    }

    @Override
    @OrderTx
    public void paySuccess(String orderNo, PayOrderRequest request) {
        runIdempotently(PAY_IDEMPOTENT_PREFIX + request.getRequestId(), () -> {
            Order order = requireOrder(orderNo);
            OrderStatus nextStatus = orderStateMachine.transit(OrderStatus.fromCode(order.getStatus()), OrderEvent.PAY_SUCCESS);
            changeStatus(order, nextStatus, "PAY_SUCCESS", "PAYMENT", request.getPaymentNo(), "payment callback succeeded");
            publishEvent(MessageType.PAYMENT_PAID, orderNo, order, Map.of(
                "orderNo", orderNo,
                "paymentNo", request.getPaymentNo()
            ));
        }, orderNo);
    }

    @Override
    @OrderTx
    public void cancel(String orderNo, String requestId) {
        runIdempotently(CANCEL_IDEMPOTENT_PREFIX + requestId, () -> {
            Order order = requireOrder(orderNo);
            OrderStatus nextStatus = orderStateMachine.transit(OrderStatus.fromCode(order.getStatus()), OrderEvent.CANCEL);
            changeStatus(order, nextStatus, "CANCEL", "USER", String.valueOf(order.getUserId()), "order cancelled by user");
            inventoryManager.release(order.getProductId(), order.getQuantity());
            couponManager.releaseCoupon(orderNo, order.getUserId());
            publishEvent(MessageType.ORDER_CANCELLED, orderNo, order, Map.of("orderNo", orderNo));
        }, orderNo);
    }

    @Override
    @OrderTx
    public void applyRefund(String orderNo, RefundOrderRequest request) {
        runIdempotently(REFUND_APPLY_IDEMPOTENT_PREFIX + request.getRequestId(), () -> {
            Order order = requireOrder(orderNo);
            OrderStatus nextStatus = orderStateMachine.transit(OrderStatus.fromCode(order.getStatus()), OrderEvent.REFUND_APPLY);
            changeStatus(order, nextStatus, "REFUND_APPLY", "USER", String.valueOf(order.getUserId()), request.getReason());
            publishEvent(MessageType.REFUND_REQUESTED, orderNo, order, Map.of(
                "orderNo", orderNo,
                "refundNo", request.getRefundNo(),
                "refundAmount", request.getRefundAmount()
            ));
        }, orderNo);
    }

    @Override
    @OrderTx
    public void refundSuccess(String orderNo, RefundOrderRequest request) {
        runIdempotently(REFUND_SUCCESS_IDEMPOTENT_PREFIX + request.getRequestId(), () -> {
            Order order = requireOrder(orderNo);
            OrderStatus nextStatus = orderStateMachine.transit(OrderStatus.fromCode(order.getStatus()), OrderEvent.REFUND_SUCCESS);
            changeStatus(order, nextStatus, "REFUND_SUCCESS", "REFUND", request.getRefundNo(), "refund succeeded");
            inventoryManager.release(order.getProductId(), order.getQuantity());
            publishEvent(MessageType.REFUND_SUCCEEDED, orderNo, order, Map.of(
                "orderNo", orderNo,
                "refundNo", request.getRefundNo(),
                "refundAmount", request.getRefundAmount()
            ));
        }, orderNo);
    }

    @Override
    @OrderTx
    public int closeTimeoutOrders(int limit) {
        int closed = 0;
        for (Order order : orderMapper.selectTimeoutPending(LocalDateTime.now(), limit)) {
            OrderStatus nextStatus = orderStateMachine.transit(OrderStatus.fromCode(order.getStatus()), OrderEvent.TIMEOUT_CLOSE);
            changeStatus(order, nextStatus, "TIMEOUT_CLOSE", "SYSTEM", null, "payment timeout closed");
            inventoryManager.release(order.getProductId(), order.getQuantity());
            couponManager.releaseCoupon(order.getOrderNo(), order.getUserId());
            publishEvent(MessageType.ORDER_CLOSED, order.getOrderNo(), order, Map.of("orderNo", order.getOrderNo()));
            closed++;
        }
        return closed;
    }

    private void runIdempotently(String idempotentKey, Runnable action, String result) {
        Optional<IdempotencyStore.Lease> acquiredLease = idempotentService.tryAcquire(idempotentKey, IDEMPOTENT_TTL);
        if (acquiredLease.isEmpty()) {
            return;
        }
        IdempotencyStore.Lease lease = acquiredLease.orElseThrow();
        try {
            action.run();
            idempotentService.markSuccess(lease, result, IDEMPOTENT_TTL);
        } catch (RuntimeException ex) {
            idempotentService.release(lease);
            throw ex;
        }
    }

    private Order requireOrder(String orderNo) {
        Order order = getOrderByOrderNo(orderNo);
        if (order == null) {
            throw new BusinessException("Order not found: " + orderNo);
        }
        return order;
    }

    private Order buildOrder(String orderNo, CreateOrderRequest request) {
        LocalDateTime now = LocalDateTime.now();
        Order order = new Order();
        order.setOrderNo(orderNo);
        order.setTenantId(0L);
        order.setUserId(request.getUserId());
        order.setChannel(request.getChannel());
        order.setProductId(request.getProductId());
        order.setQuantity(request.getQuantity());
        order.setTotalAmount(request.getTotalAmount());
        order.setPayAmount(request.getTotalAmount());
        order.setStatus(OrderStatus.PENDING.getCode());
        order.setAddress(request.getAddress());
        order.setRemark(request.getRemark());
        order.setPayExpireTime(now.plusMinutes(30));
        order.setCreateUserId(request.getUserId());
        order.setUpdateUserId(request.getUserId());
        order.setCreateTime(now);
        order.setUpdateTime(now);
        order.setDeleted(0);
        return order;
    }

    private OrderItem buildOrderItem(Order order, CreateOrderRequest request) {
        LocalDateTime now = LocalDateTime.now();
        OrderItem item = new OrderItem();
        item.setOrderId(order.getOrderId());
        item.setOrderNo(order.getOrderNo());
        item.setTenantId(order.getTenantId());
        item.setProductId(request.getProductId());
        item.setProductName(request.getProductName());
        item.setQuantity(request.getQuantity());
        item.setSalePrice(request.getTotalAmount().divide(BigDecimal.valueOf(request.getQuantity()), 2, RoundingMode.HALF_UP));
        item.setPayAmount(request.getTotalAmount());
        item.setCreateUserId(request.getUserId());
        item.setUpdateUserId(request.getUserId());
        item.setCreateTime(now);
        item.setUpdateTime(now);
        item.setDeleted(0);
        return item;
    }

    private void changeStatus(Order order, OrderStatus nextStatus, String event, String operatorType, String operatorId, String remark) {
        OrderStatus from = OrderStatus.fromCode(order.getStatus());
        LocalDateTime updateTime = LocalDateTime.now();
        int updated = orderMapper.updateStatusIfCurrent(order.getOrderNo(), from.getCode(), nextStatus.getCode(), updateTime);
        if (updated == 0) {
            throw new BusinessException("Order status changed concurrently: " + order.getOrderNo());
        }
        order.setStatus(nextStatus.getCode());
        order.setUpdateTime(updateTime);
        appendLog(order.getOrderNo(), from, nextStatus, event, operatorType, operatorId, remark);
    }

    private void appendLog(String orderNo, OrderStatus from, OrderStatus to, String event, String operatorType, String operatorId, String remark) {
        LocalDateTime now = LocalDateTime.now();
        OrderLog logRecord = new OrderLog();
        logRecord.setOrderNo(orderNo);
        logRecord.setFromStatus(from == null ? null : from.getCode());
        logRecord.setToStatus(to.getCode());
        logRecord.setEvent(event);
        logRecord.setOperatorType(operatorType);
        logRecord.setOperatorId(operatorId);
        logRecord.setRemark(remark);
        logRecord.setTenantId(0L);
        logRecord.setCreateTime(now);
        logRecord.setUpdateTime(now);
        logRecord.setDeleted(0);
        orderLogMapper.insert(logRecord);
    }

    private OrderBizStrategy resolveStrategy(OrderCreateContext context) {
        return orderBizStrategies.stream()
            .filter(strategy -> strategy.supports(context))
            .findFirst()
            .orElseThrow(() -> new BusinessException("No order strategy matched"));
    }

    private void publishEvent(MessageType messageType, String businessKey, Order order, Map<String, Object> payload) {
        OrderDomainEvent event = OrderDomainEvent.builder()
            .messageType(messageType)
            .businessKey(businessKey)
            .order(order)
            .payload(payload)
            .build();
        orderEventHandlers.stream()
            .filter(handler -> handler.supports(event))
            .forEach(handler -> handler.handle(event));
    }
}
