package com.alibaba.order.extension.biz;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(Integer.MAX_VALUE)
public class DefaultOrderBizStrategy implements OrderBizStrategy {
    @Override
    public boolean supports(OrderCreateContext context) {
        return true;
    }
}
