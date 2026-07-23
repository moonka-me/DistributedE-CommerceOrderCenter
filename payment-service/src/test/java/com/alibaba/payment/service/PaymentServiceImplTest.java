package com.alibaba.payment.service;

import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.payment.dto.PaymentCallbackRequest;
import com.alibaba.payment.manager.OrderManager;
import com.alibaba.payment.manager.PaymentSignatureVerifier;
import com.alibaba.payment.service.impl.PaymentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class PaymentServiceImplTest {
    private static final String SIGNATURE_SECRET = "test-payment-secret";

    private OrderManager orderManager;
    private PaymentSignatureVerifier signatureVerifier;
    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        orderManager = mock(OrderManager.class);
        signatureVerifier = new PaymentSignatureVerifier(SIGNATURE_SECRET);
        paymentService = new PaymentServiceImpl(new MemoryIdempotentService(), orderManager, signatureVerifier);
    }

    @Test
    void shouldNotifyOrderOnceForDuplicateSuccessCallback() {
        PaymentCallbackRequest request = successRequest("PAY-1");

        paymentService.handlePaymentCallback(request);
        paymentService.handlePaymentCallback(request);

        verify(orderManager, times(1)).notifyPaySuccess(request, "ORD-1:PAY-1");
    }

    @Test
    void shouldReleaseIdempotentKeyWhenNotifyOrderFails() {
        PaymentCallbackRequest request = successRequest("PAY-FAIL");
        doThrow(new BusinessException("remote failed"))
            .doNothing()
            .when(orderManager).notifyPaySuccess(request, "ORD-1:PAY-FAIL");

        assertThrows(BusinessException.class, () -> paymentService.handlePaymentCallback(request));
        paymentService.handlePaymentCallback(request);

        verify(orderManager, times(2)).notifyPaySuccess(request, "ORD-1:PAY-FAIL");
    }

    @Test
    void shouldIgnoreNonSuccessCallback() {
        PaymentCallbackRequest request = successRequest("PAY-2");
        request.setPaymentStatus(0);
        request.setSign(signatureVerifier.sign(request));

        paymentService.handlePaymentCallback(request);

        verify(orderManager, never()).notifyPaySuccess(request, "ORD-1:PAY-2");
    }

    @Test
    void shouldRejectInvalidSignature() {
        PaymentCallbackRequest request = successRequest("PAY-3");
        request.setSign("bad-signature");

        assertThrows(BusinessException.class, () -> paymentService.handlePaymentCallback(request));
        verify(orderManager, never()).notifyPaySuccess(request, "ORD-1:PAY-3");
    }

    @Test
    void shouldRejectBlankSignature() {
        PaymentCallbackRequest request = successRequest("PAY-4");
        request.setSign(null);

        assertThrows(BusinessException.class, () -> paymentService.handlePaymentCallback(request));
        verify(orderManager, never()).notifyPaySuccess(request, "ORD-1:PAY-4");
    }

    private PaymentCallbackRequest successRequest(String paymentNo) {
        PaymentCallbackRequest request = new PaymentCallbackRequest();
        request.setOrderNo("ORD-1");
        request.setPaymentNo(paymentNo);
        request.setPaymentStatus(1);
        request.setPaymentAmount(new BigDecimal("20.00"));
        request.setSign(signatureVerifier.sign(request));
        return request;
    }
}
