package com.alibaba.order.common.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Redis分布式锁（Redlock简化版）
 * 解决库存并发扣减、订单号生成等并发问题
 */
@Slf4j
public class RedisDistributedLock {
    
    private final StringRedisTemplate redisTemplate;
    private static final String LOCK_PREFIX = "lock:";
    private static final String LOCK_SCRIPT = 
        "if redis.call('get', KEYS[1]) == ARGV[1] then " +
        "return redis.call('del', KEYS[1]) " +
        "else return 0 end";
    
    public RedisDistributedLock(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 加锁
     * @param key 锁的key
     * @param expireTime 过期时间（秒）
     * @return 锁的value，用于释放锁
     */
    public String lock(String key, long expireTime) {
        String lockKey = LOCK_PREFIX + key;
        String lockValue = UUID.randomUUID().toString();
        
        Boolean success = redisTemplate.opsForValue()
            .setIfAbsent(lockKey, lockValue, expireTime, TimeUnit.SECONDS);
        
        if (Boolean.TRUE.equals(success)) {
            log.debug("获取锁成功: {}", lockKey);
            return lockValue;
        }
        
        log.debug("获取锁失败: {}", lockKey);
        return null;
    }

    /**
     * 释放锁
     * @param key 锁的key
     * @param lockValue 锁的value
     * @return 是否释放成功
     */
    public boolean unlock(String key, String lockValue) {
        String lockKey = LOCK_PREFIX + key;
        
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText(LOCK_SCRIPT);
        script.setResultType(Long.class);
        
        Long result = redisTemplate.execute(script, 
            Collections.singletonList(lockKey), lockValue);
        
        boolean success = result != null && result == 1;
        if (success) {
            log.debug("释放锁成功: {}", lockKey);
        } else {
            log.warn("释放锁失败: {}, lockValue: {}", lockKey, lockValue);
        }
        
        return success;
    }

    /**
     * 尝试加锁（非阻塞）
     * @param key 锁的key
     * @param expireTime 过期时间（秒）
     * @param waitTime 等待时间（秒）
     * @return 锁的value，失败返回null
     */
    public String tryLock(String key, long expireTime, long waitTime) {
        long endTime = System.currentTimeMillis() + waitTime * 1000;
        
        while (System.currentTimeMillis() < endTime) {
            String lockValue = lock(key, expireTime);
            if (lockValue != null) {
                return lockValue;
            }
            
            try {
                Thread.sleep(100); // 等待100ms后重试
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        
        return null;
    }
}
