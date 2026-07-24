package com.alibaba.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.StringJoiner;

@Data
public class CreateOrderRequest {
    @NotBlank(message = "requestId must not be blank")
    private String requestId;

    @NotBlank(message = "channel must not be blank")
    private String channel = "DEFAULT";

    private Long couponId;

    private String address;
    private String remark;

    @Valid
    @NotEmpty(message = "items must not be empty")
    @Size(max = 100, message = "items must not contain more than 100 entries")
    private List<CreateOrderItemRequest> items = new ArrayList<>();

    /**
     * Builds a deterministic payload hash for durable create idempotency.
     * Item order is normalized because the order aggregate does not assign meaning to list position.
     */
    public String canonicalHash() {
        List<CreateOrderItemRequest> canonicalItems = items == null
            ? List.of()
            : items.stream()
                .sorted(Comparator
                    .comparing(CreateOrderItemRequest::getProductId, Comparator.nullsFirst(Comparator.naturalOrder()))
                    .thenComparing(CreateOrderItemRequest::getProductName, Comparator.nullsFirst(String::compareTo))
                    .thenComparing(CreateOrderItemRequest::getQuantity, Comparator.nullsFirst(Comparator.naturalOrder()))
                    .thenComparing(CreateOrderItemRequest::getSalePrice, Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();

        StringJoiner canonical = new StringJoiner(";");
        canonical.add(field("channel", channel));
        canonical.add(field("couponId", couponId));
        canonical.add(field("address", address));
        canonical.add(field("remark", remark));
        canonical.add(field("items", canonicalItems.size()));
        for (CreateOrderItemRequest item : canonicalItems) {
            canonical.add(field("productId", item.getProductId()));
            canonical.add(field("productName", item.getProductName()));
            canonical.add(field("quantity", item.getQuantity()));
            canonical.add(field("salePrice", canonicalAmount(item.getSalePrice())));
        }
        return sha256(canonical.toString());
    }

    private static String field(String name, Object value) {
        String text = value == null ? "<null>" : String.valueOf(value);
        return name + "=" + text.length() + ":" + text;
    }

    private static String canonicalAmount(BigDecimal amount) {
        return amount == null ? null : amount.stripTrailingZeros().toPlainString();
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
