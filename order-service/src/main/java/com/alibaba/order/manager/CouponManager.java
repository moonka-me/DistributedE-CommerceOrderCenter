package com.alibaba.order.manager;

import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Component
public class CouponManager {
    private static final ParameterizedTypeReference<Result<Boolean>> BOOLEAN_RESULT =
        new ParameterizedTypeReference<>() {
        };

    private final RestTemplate restTemplate;
    private final String couponBaseUrl;
    private final boolean failOpen;

    public CouponManager(RestTemplate orderRestTemplate,
                         @Value("${order.dependency.coupon.base-url:http://localhost:8084}") String couponBaseUrl,
                         @Value("${order.dependency.coupon.fail-open:true}") boolean failOpen) {
        this.restTemplate = orderRestTemplate;
        this.couponBaseUrl = trimTrailingSlash(couponBaseUrl);
        this.failOpen = failOpen;
    }

    public void lockCoupon(String orderNo, Long userId) {
        validate(orderNo, userId);
        boolean success = invokeCoupon("/api/coupon/lock", orderNo, userId, "lock");
        if (!success) {
            throw new BusinessException("Coupon lock rejected: orderNo=" + orderNo);
        }
        log.info("Coupon locked: orderNo={}, userId={}", orderNo, userId);
    }

    public void releaseCoupon(String orderNo, Long userId) {
        validate(orderNo, userId);
        boolean success = invokeCoupon("/api/coupon/release", orderNo, userId, "release");
        if (!success) {
            throw new BusinessException("Coupon release rejected: orderNo=" + orderNo);
        }
        log.info("Coupon released: orderNo={}, userId={}", orderNo, userId);
    }

    private boolean invokeCoupon(String path, String orderNo, Long userId, String operation) {
        try {
            Result<Boolean> result = restTemplate.exchange(
                couponBaseUrl + path + "?orderNo={orderNo}&userId={userId}",
                HttpMethod.POST,
                null,
                BOOLEAN_RESULT,
                orderNo,
                userId
            ).getBody();
            if (result == null || result.getCode() == null || result.getCode() != 200) {
                throw new BusinessException("Coupon " + operation + " rejected");
            }
            return Boolean.TRUE.equals(result.getData());
        } catch (RuntimeException ex) {
            if (failOpen) {
                log.warn("Coupon dependency is fail-open, skip {}: orderNo={}, userId={}, error={}",
                    operation, orderNo, userId, ex.getMessage());
                return true;
            }
            if (ex instanceof BusinessException) {
                throw (BusinessException) ex;
            }
            throw new BusinessException("Coupon " + operation + " failed: " + ex.getMessage());
        }
    }

    private void validate(String orderNo, Long userId) {
        if (orderNo == null || orderNo.isBlank() || userId == null) {
            throw new BusinessException("Invalid coupon request");
        }
    }

    private String trimTrailingSlash(String value) {
        if (value == null || value.isBlank()) {
            return "http://localhost:8084";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
