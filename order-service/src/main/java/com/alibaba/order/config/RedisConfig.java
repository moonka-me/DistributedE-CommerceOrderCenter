package com.alibaba.order.config;

import com.alibaba.order.common.idempotent.IdempotentService;
import com.alibaba.order.common.statemachine.OrderStateMachine;
import com.alibaba.order.common.util.RedisDistributedLock;
import com.alibaba.order.common.util.SnowflakeIdGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
public class RedisConfig {
    @Bean
    public RedisDistributedLock redisDistributedLock(StringRedisTemplate redisTemplate) {
        return new RedisDistributedLock(redisTemplate);
    }

    @Bean
    public SnowflakeIdGenerator snowflakeIdGenerator() {
        return new SnowflakeIdGenerator(1, 1);
    }

    @Bean
    public IdempotentService idempotentService(StringRedisTemplate redisTemplate) {
        return new IdempotentService(redisTemplate);
    }

    @Bean
    public OrderStateMachine orderStateMachine() {
        return new OrderStateMachine();
    }
}
