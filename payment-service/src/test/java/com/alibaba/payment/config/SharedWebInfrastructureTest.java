package com.alibaba.payment.config;

import org.junit.jupiter.api.Test;
import org.springframework.util.ClassUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;

class SharedWebInfrastructureTest {
    @Test
    void shouldUseCommonExceptionAdviceOnly() {
        assertFalse(ClassUtils.isPresent(
            "com.alibaba.payment.config.GlobalExceptionHandler",
            Thread.currentThread().getContextClassLoader()));
    }
}
