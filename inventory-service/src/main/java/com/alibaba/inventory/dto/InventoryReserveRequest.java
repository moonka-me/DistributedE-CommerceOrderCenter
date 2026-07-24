package com.alibaba.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.List;
import java.util.StringJoiner;

@Data
public class InventoryReserveRequest {
    @NotNull
    private Long tenantId;

    @NotBlank
    private String orderNo;

    @NotBlank
    private String requestId;

    @Valid
    @NotEmpty
    private List<Item> items;

    /**
     * The reservation hash excludes requestId so a retried command can use a
     * new transport request id without changing the business payload.
     */
    public String canonicalHash() {
        List<Item> canonicalItems = items == null
            ? List.of()
            : items.stream()
                .sorted(Comparator
                    .comparing(Item::getProductId, Comparator.nullsFirst(Comparator.naturalOrder()))
                    .thenComparing(Item::getQuantity, Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();

        StringJoiner canonical = new StringJoiner(";");
        canonical.add(field("tenantId", tenantId));
        canonical.add(field("orderNo", orderNo));
        canonical.add(field("items", canonicalItems.size()));
        for (Item item : canonicalItems) {
            canonical.add(field("productId", item.getProductId()));
            canonical.add(field("quantity", item.getQuantity()));
        }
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

    @Data
    public static class Item {
        @NotNull
        private Long productId;

        @NotNull
        @Positive
        private Integer quantity;
    }
}
