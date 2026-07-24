package com.alibaba.payment.manager;

import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.payment.dto.PaymentCallbackRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
public class OrderManager {
    private final RestTemplate restTemplate;

    public void notifyPaySuccess(PaymentCallbackRequest request, String requestId) {
        PayOrderRequest payOrderRequest = new PayOrderRequest();
        payOrderRequest.setPaymentNo(request.getPaymentNo());
        payOrderRequest.setPaymentAmount(request.getPaymentAmount());
        payOrderRequest.setRequestId(requestId);
        try {
            restTemplate.postForObject(
                "http://order-service/api/order/{orderNo}/pay-success",
                payOrderRequest,
                String.class,
                request.getOrderNo()
            );
        } catch (RuntimeException ex) {
            throw new BusinessException("Notify order payment success failed: " + ex.getMessage());
        }
    }

    @Data
    static class PayOrderRequest {
        private String paymentNo;
        private BigDecimal paymentAmount;
        private String requestId;
    }
}
