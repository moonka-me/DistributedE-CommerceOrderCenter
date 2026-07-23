package com.alibaba.order.manager;

import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.result.Result;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DependencyFallbackManagerTest {
    @Test
    void inventoryShouldValidateRequestEvenWhenFailOpen() {
        InventoryManager manager = new InventoryManager(mock(RestTemplate.class), "http://inventory-service", true);

        assertThrows(BusinessException.class, () -> manager.deduct(1001L, 0));
    }

    @Test
    void inventoryShouldCallRemoteDeductAndReleaseWhenAvailable() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        InventoryManager manager = new InventoryManager(restTemplate, "http://inventory-service", false);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), eq(null),
            anyParameterizedResult(), any(), any()))
            .thenReturn(ResponseEntity.ok(Result.success(true)));

        assertDoesNotThrow(() -> manager.deduct(1001L, 1));
        assertDoesNotThrow(() -> manager.release(1001L, 1));
        verify(restTemplate).exchange(eq("http://inventory-service/api/inventory/try-deduct?productId={productId}&quantity={quantity}"),
            eq(HttpMethod.POST), eq(null), anyParameterizedResult(), eq(1001L), eq(1));
        verify(restTemplate).exchange(eq("http://inventory-service/api/inventory/cancel-deduct?productId={productId}&quantity={quantity}"),
            eq(HttpMethod.POST), eq(null), anyParameterizedResult(), eq(1001L), eq(1));
    }

    @Test
    void inventoryShouldFailFastWhenRemoteReturnsFalse() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        InventoryManager manager = new InventoryManager(restTemplate, "http://inventory-service", false);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), eq(null),
            anyParameterizedResult(), any(), any()))
            .thenReturn(ResponseEntity.ok(Result.success(false)));

        assertThrows(BusinessException.class, () -> manager.deduct(1001L, 1));
    }

    @Test
    void inventoryShouldFailFastWhenRemoteUnavailableAndFailOpenDisabled() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        InventoryManager manager = new InventoryManager(restTemplate, "http://inventory-service", false);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), eq(null),
            anyParameterizedResult(), any(), any()))
            .thenThrow(new ResourceAccessException("timeout"));

        assertThrows(BusinessException.class, () -> manager.deduct(1001L, 1));
    }

    @Test
    void inventoryCanSkipRemoteFailureWhenFailOpen() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        InventoryManager manager = new InventoryManager(restTemplate, "http://inventory-service", true);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), eq(null),
            anyParameterizedResult(), any(), any()))
            .thenThrow(new ResourceAccessException("timeout"));

        assertDoesNotThrow(() -> manager.deduct(1001L, 1));
        assertDoesNotThrow(() -> manager.release(1001L, 1));
    }

    @Test
    void couponShouldValidateRequestEvenWhenFailOpen() {
        CouponManager manager = new CouponManager(mock(RestTemplate.class), "http://coupon-service", true);

        assertThrows(BusinessException.class, () -> manager.lockCoupon("", 10L));
        assertThrows(BusinessException.class, () -> manager.releaseCoupon("ORD-1", null));
    }

    @Test
    void couponShouldCallRemoteLockAndReleaseWhenAvailable() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        CouponManager manager = new CouponManager(restTemplate, "http://coupon-service", false);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), eq(null),
            anyParameterizedResult(), any(), any()))
            .thenReturn(ResponseEntity.ok(Result.success(true)));

        assertDoesNotThrow(() -> manager.lockCoupon("ORD-1", 10L));
        assertDoesNotThrow(() -> manager.releaseCoupon("ORD-1", 10L));
        verify(restTemplate).exchange(eq("http://coupon-service/api/coupon/lock?orderNo={orderNo}&userId={userId}"),
            eq(HttpMethod.POST), eq(null), anyParameterizedResult(), eq("ORD-1"), eq(10L));
        verify(restTemplate).exchange(eq("http://coupon-service/api/coupon/release?orderNo={orderNo}&userId={userId}"),
            eq(HttpMethod.POST), eq(null), anyParameterizedResult(), eq("ORD-1"), eq(10L));
    }

    @Test
    void couponShouldFailFastWhenRemoteReturnsFalse() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        CouponManager manager = new CouponManager(restTemplate, "http://coupon-service", false);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), eq(null),
            anyParameterizedResult(), any(), any()))
            .thenReturn(ResponseEntity.ok(Result.success(false)));

        assertThrows(BusinessException.class, () -> manager.lockCoupon("ORD-1", 10L));
    }

    @Test
    void couponShouldFailFastWhenRemoteUnavailableAndFailOpenDisabled() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        CouponManager manager = new CouponManager(restTemplate, "http://coupon-service", false);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), eq(null),
            anyParameterizedResult(), any(), any()))
            .thenThrow(new ResourceAccessException("timeout"));

        assertThrows(BusinessException.class, () -> manager.lockCoupon("ORD-1", 10L));
    }

    @Test
    void couponCanSkipRemoteFailureWhenFailOpen() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        CouponManager manager = new CouponManager(restTemplate, "http://coupon-service", true);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), eq(null),
            anyParameterizedResult(), any(), any()))
            .thenThrow(new ResourceAccessException("timeout"));

        assertDoesNotThrow(() -> manager.lockCoupon("ORD-1", 10L));
        assertDoesNotThrow(() -> manager.releaseCoupon("ORD-1", 10L));
    }

    private ParameterizedTypeReference<Result<Boolean>> anyParameterizedResult() {
        return org.mockito.ArgumentMatchers.<ParameterizedTypeReference<Result<Boolean>>>any();
    }
}
