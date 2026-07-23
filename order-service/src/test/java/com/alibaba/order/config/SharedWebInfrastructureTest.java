package com.alibaba.order.config;

import org.junit.jupiter.api.Test;
import org.springframework.util.ClassUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;

class SharedWebInfrastructureTest {
    @Test
    void shouldUseCommonExceptionAdviceOnly() {
        assertFalse(ClassUtils.isPresent(
            "com.alibaba.order.config.GlobalExceptionHandler",
            Thread.currentThread().getContextClassLoader()));
    }
}
