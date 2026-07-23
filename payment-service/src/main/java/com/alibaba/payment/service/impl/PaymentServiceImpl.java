package com.alibaba.payment.service.impl;

import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.idempotent.IdempotentService;
import com.alibaba.order.common.idempotent.IdempotencyStore;
import com.alibaba.payment.dto.PaymentCallbackRequest;
import com.alibaba.payment.manager.OrderManager;
import com.alibaba.payment.manager.PaymentSignatureVerifier;
import com.alibaba.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {
    private static final String PAYMENT_CALLBACK_PREFIX = "idem:payment:callback:";
    private static final Duration IDEMPOTENT_TTL = Duration.ofHours(24);

    private final IdempotentService idempotentService;
    private final OrderManager orderManager;
    private final PaymentSignatureVerifier signatureVerifier;

    @Override
    public void handlePaymentCallback(PaymentCallbackRequest request) {
        signatureVerifier.verify(request);
        if (!Integer.valueOf(1).equals(request.getPaymentStatus())) {
            log.info("Ignore non-success payment callback: orderNo={}, paymentNo={}, status={}",
                request.getOrderNo(), request.getPaymentNo(), request.getPaymentStatus());
            return;
        }

        String idempotentKey = PAYMENT_CALLBACK_PREFIX + request.getOrderNo() + ":" + request.getPaymentNo();
        IdempotencyStore.Lease lease = idempotentService.tryAcquire(idempotentKey, IDEMPOTENT_TTL)
            .orElse(null);
        if (lease == null) {
            log.info("Duplicate payment callback ignored: orderNo={}, paymentNo={}", request.getOrderNo(), request.getPaymentNo());
            return;
        }

        try {
            orderManager.notifyPaySuccess(request, request.getOrderNo() + ":" + request.getPaymentNo());
            idempotentService.markSuccess(lease, "SUCCESS", IDEMPOTENT_TTL);
            log.info("Payment callback handled: orderNo={}, paymentNo={}", request.getOrderNo(), request.getPaymentNo());
        } catch (RuntimeException ex) {
            idempotentService.release(lease);
            throw ex;
        }
    }

}
