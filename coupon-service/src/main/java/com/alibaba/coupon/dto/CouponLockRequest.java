package com.alibaba.coupon.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.StringJoiner;

@Data
public class CouponLockRequest {
    @NotNull
    @Positive
    private Long tenantId;

    @NotNull
    @Positive
    private Long userId;

    @NotNull
    @Positive
    private Long couponId;

    @NotBlank
    private String orderNo;

    @NotBlank
    private String requestId;

    public String canonicalHash() {
        StringJoiner canonical = new StringJoiner(";");
        canonical.add(field("tenantId", tenantId));
        canonical.add(field("userId", userId));
        canonical.add(field("couponId", couponId));
        canonical.add(field("orderNo", orderNo));
        return sha256(canonical.toString());
    }

    private static String field(String name, Object value) {
        String text = value == null ? "<null>" : String.valueOf(value);
        return name + "=" + text.length() + ":" + text;
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte item : digest) {
                result.append(String.format("%02x", item));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
