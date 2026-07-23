package com.alibaba.payment.manager;

import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.payment.dto.PaymentCallbackRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@Component
public class PaymentSignatureVerifier {
    private static final String ALGORITHM = "HmacSHA256";

    private final String secret;

    public PaymentSignatureVerifier(@Value("${payment.signature.secret:dev-payment-secret}") String secret) {
        this.secret = secret;
    }

    public void verify(PaymentCallbackRequest request) {
        validatePayload(request);
        if (!StringUtils.hasText(request.getSign())) {
            throw new BusinessException("Invalid payment signature");
        }
        String expected = sign(request);
        if (!MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8),
            request.getSign().getBytes(StandardCharsets.UTF_8))) {
            throw new BusinessException("Invalid payment signature");
        }
    }

    public String sign(PaymentCallbackRequest request) {
        validatePayload(request);
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(canonicalPayload(request).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new BusinessException("Payment signature calculation failed");
        }
    }

    private void validatePayload(PaymentCallbackRequest request) {
        if (!StringUtils.hasText(request.getOrderNo())
            || !StringUtils.hasText(request.getPaymentNo())
            || request.getPaymentStatus() == null
            || request.getPaymentAmount() == null) {
            throw new BusinessException("Invalid payment callback payload");
        }
    }

    private String canonicalPayload(PaymentCallbackRequest request) {
        String amount = request.getPaymentAmount()
            .setScale(2, RoundingMode.HALF_UP)
            .toPlainString();
        return "orderNo=" + request.getOrderNo()
            + "&paymentNo=" + request.getPaymentNo()
            + "&paymentStatus=" + request.getPaymentStatus()
            + "&paymentAmount=" + amount;
    }
}
