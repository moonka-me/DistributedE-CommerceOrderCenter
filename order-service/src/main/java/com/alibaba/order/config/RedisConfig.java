package com.alibaba.order.config;

import com.alibaba.order.common.util.RedisDistributedLock;
import com.alibaba.order.common.util.SnowflakeIdGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Redis配置
 */
@Configuration
public class RedisConfig {
    
    @Bean
    public RedisDistributedLock redisDistributedLock(StringRedisTemplate redisTemplate) {
        return new RedisDistributedLock(redisTemplate);
    }
    
    @Bean
    public SnowflakeIdGenerator snowflakeIdGenerator() {
        // 实际应该从配置文件读取workerId和datacenterId
        return new SnowflakeIdGenerator(1, 1);
    }
}
