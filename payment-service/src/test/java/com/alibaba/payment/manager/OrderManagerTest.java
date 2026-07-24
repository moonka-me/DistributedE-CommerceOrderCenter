package com.alibaba.payment.manager;

import com.alibaba.payment.dto.PaymentCallbackRequest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class OrderManagerTest {
    @Test
    void shouldForwardSignedPaymentAmountToOrderService() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        OrderManager manager = new OrderManager(restTemplate);
        PaymentCallbackRequest callback = new PaymentCallbackRequest();
        callback.setOrderNo("ORD-1");
        callback.setPaymentNo("PAY-1");
        callback.setPaymentAmount(new BigDecimal("20.00"));

        manager.notifyPaySuccess(callback, "REQ-1");

        ArgumentCaptor<OrderManager.PayOrderRequest> body =
            ArgumentCaptor.forClass(OrderManager.PayOrderRequest.class);
        verify(restTemplate).postForObject(
            eq("http://order-service/api/order/{orderNo}/pay-success"),
            body.capture(),
            eq(String.class),
            eq("ORD-1")
        );
        assertEquals("PAY-1", body.getValue().getPaymentNo());
        assertEquals(new BigDecimal("20.00"), body.getValue().getPaymentAmount());
        assertEquals("REQ-1", body.getValue().getRequestId());
    }
}
