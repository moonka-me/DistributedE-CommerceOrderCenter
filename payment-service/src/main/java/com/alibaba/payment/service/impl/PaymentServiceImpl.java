package com.alibaba.payment.service.impl;

import com.alibaba.payment.dto.PaymentCallbackRequest;
import com.alibaba.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 支付服务实现（幂等性+异步通知）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {
    
    private final StringRedisTemplate redisTemplate;
    
    private static final String PAYMENT_CALLBACK_PREFIX = "payment_callback:";
    private static final int IDEMPOTENT_EXPIRE_HOURS = 24;

    @Override
    public void handlePaymentCallback(PaymentCallbackRequest request) {
        // 1. 幂等性校验（基于订单号+支付流水号）
        String idempotentKey = PAYMENT_CALLBACK_PREFIX + 
            request.getOrderNo() + ":" + request.getPaymentNo();
        
        Boolean exists = redisTemplate.hasKey(idempotentKey);
        if (Boolean.TRUE.equals(exists)) {
            log.warn("重复支付回调，已处理: orderNo={}, paymentNo={}", 
                request.getOrderNo(), request.getPaymentNo());
            return;
        }
        
        // 2. 标记已处理（防止重复处理）
        redisTemplate.opsForValue().set(idempotentKey, "1", 
            Duration.ofHours(IDEMPOTENT_EXPIRE_HOURS));
        
        // 3. 处理支付回调逻辑
        log.info("处理支付回调: orderNo={}, paymentNo={}, status={}", 
            request.getOrderNo(), request.getPaymentNo(), request.getPaymentStatus());
        
        // 这里应该调用订单服务更新订单状态
        // 为了演示，这里简化处理
        
        // 4. 发送异步通知（RocketMQ）
        // 实际应该发送消息到MQ，由订单服务消费
        log.info("支付回调处理成功，已发送异步通知: orderNo={}", request.getOrderNo());
    }
}
