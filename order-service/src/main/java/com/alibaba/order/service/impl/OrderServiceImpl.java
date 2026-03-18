package com.alibaba.order.service.impl;

import com.alibaba.order.common.constant.OrderStatus;
import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.util.RedisDistributedLock;
import com.alibaba.order.common.util.SnowflakeIdGenerator;
import com.alibaba.order.dto.CreateOrderRequest;
import com.alibaba.order.entity.Order;
import com.alibaba.order.mapper.OrderMapper;
import com.alibaba.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 订单服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {
    
    private final OrderMapper orderMapper;
    private final StringRedisTemplate redisTemplate;
    private final RedisDistributedLock distributedLock;
    private final SnowflakeIdGenerator idGenerator;
    
    private static final String ORDER_CACHE_PREFIX = "order:";
    private static final String IDEMPOTENT_PREFIX = "idempotent:";
    private static final int CACHE_EXPIRE_SECONDS = 3600; // 1小时

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Order createOrder(CreateOrderRequest request) {
        // 1. 幂等性校验
        if (request.getRequestId() != null) {
            String idempotentKey = IDEMPOTENT_PREFIX + request.getRequestId();
            Boolean exists = redisTemplate.hasKey(idempotentKey);
            if (Boolean.TRUE.equals(exists)) {
                String orderNo = redisTemplate.opsForValue().get(idempotentKey);
                log.warn("重复请求，返回已创建订单: requestId={}, orderNo={}", 
                    request.getRequestId(), orderNo);
                return getOrderByOrderNo(orderNo);
            }
        }
        
        // 2. 生成订单号（雪花算法）
        String orderNo = "ORD" + idGenerator.nextId();
        log.info("生成订单号: {}", orderNo);
        
        // 3. 创建订单实体
        Order order = new Order();
        order.setOrderNo(orderNo);
        order.setUserId(request.getUserId());
        order.setProductId(request.getProductId());
        order.setQuantity(request.getQuantity());
        order.setTotalAmount(request.getTotalAmount());
        order.setPayAmount(request.getTotalAmount());
        order.setStatus(OrderStatus.PENDING.getCode());
        order.setAddress(request.getAddress());
        order.setRemark(request.getRemark());
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        order.setDeleted(0);
        
        // 4. 保存订单
        orderMapper.insert(order);
        log.info("订单创建成功: orderNo={}, orderId={}", orderNo, order.getOrderId());
        
        // 5. 缓存订单（延迟双删策略）
        cacheOrder(order);
        
        // 6. 幂等性标记
        if (request.getRequestId() != null) {
            String idempotentKey = IDEMPOTENT_PREFIX + request.getRequestId();
            redisTemplate.opsForValue().set(idempotentKey, orderNo, 
                java.time.Duration.ofHours(24));
        }
        
        return order;
    }

    @Override
    public Order getOrderByOrderNo(String orderNo) {
        // 1. 先查缓存
        String cacheKey = ORDER_CACHE_PREFIX + orderNo;
        String cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            log.debug("从缓存获取订单: {}", orderNo);
            // 这里简化处理，实际应该反序列化JSON
            // 为了演示，这里还是查数据库
        }
        
        // 2. 查数据库
        Order order = orderMapper.selectOne(
            new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNo, orderNo)
                .last("LIMIT 1")
        );
        
        if (order != null) {
            // 3. 回写缓存
            cacheOrder(order);
        }
        
        return order;
    }

    @Override
    public Order getOrderById(Long orderId) {
        return orderMapper.selectById(orderId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOrderStatus(String orderNo, Integer status) {
        Order order = getOrderByOrderNo(orderNo);
        if (order == null) {
            throw new BusinessException("订单不存在: " + orderNo);
        }
        
        // 状态机校验
        OrderStatus currentStatus = OrderStatus.fromCode(order.getStatus());
        OrderStatus newStatus = OrderStatus.fromCode(status);
        
        // 简化状态流转校验
        if (currentStatus == OrderStatus.PENDING && newStatus == OrderStatus.PAID) {
            // 待支付 -> 已支付
        } else if (currentStatus == OrderStatus.PAID && newStatus == OrderStatus.REFUNDING) {
            // 已支付 -> 退款中
        } else if (currentStatus == OrderStatus.REFUNDING && newStatus == OrderStatus.REFUNDED) {
            // 退款中 -> 已退款
        } else {
            throw new BusinessException("订单状态流转不合法: " + currentStatus.getDesc() + " -> " + newStatus.getDesc());
        }
        
        order.setStatus(status);
        order.setUpdateTime(LocalDateTime.now());
        orderMapper.updateById(order);
        
        // 删除缓存（延迟双删）
        deleteOrderCache(orderNo);
        
        log.info("订单状态更新成功: orderNo={}, status={}", orderNo, newStatus.getDesc());
    }
    
    /**
     * 缓存订单
     */
    private void cacheOrder(Order order) {
        String cacheKey = ORDER_CACHE_PREFIX + order.getOrderNo();
        // 简化处理，实际应该序列化为JSON
        redisTemplate.opsForValue().set(cacheKey, order.getOrderNo(), 
            java.time.Duration.ofSeconds(CACHE_EXPIRE_SECONDS));
    }
    
    /**
     * 删除订单缓存（延迟双删）
     */
    private void deleteOrderCache(String orderNo) {
        String cacheKey = ORDER_CACHE_PREFIX + orderNo;
        redisTemplate.delete(cacheKey);
        
        // 延迟删除（异步执行，这里简化处理）
        new Thread(() -> {
            try {
                Thread.sleep(500);
                redisTemplate.delete(cacheKey);
                log.debug("延迟删除缓存: {}", cacheKey);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }).start();
    }
}
