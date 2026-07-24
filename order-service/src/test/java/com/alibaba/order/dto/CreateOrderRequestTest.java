package com.alibaba.order.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreateOrderRequestTest {
    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void shouldRejectInvalidNormalizedCreateRequest() {
        CreateOrderRequest request = validRequest();
        request.setRequestId(" ");
        request.setItems(List.of());

        assertTrue(validator.validate(request).size() >= 2);

        CreateOrderItemRequest invalidItem = validItem(1001L, 1, "10.00");
        invalidItem.setQuantity(0);
        invalidItem.setSalePrice(new BigDecimal("-0.01"));
        request.setRequestId("REQ-1");
        request.setItems(List.of(invalidItem));

        assertEquals(2, validator.validate(request).size());
    }

    @Test
    void shouldRejectMoreThanOneHundredItems() {
        CreateOrderRequest request = validRequest();
        List<CreateOrderItemRequest> items = new ArrayList<>();
        for (int index = 0; index < 101; index++) {
            items.add(validItem((long) index + 1, 1, "1.00"));
        }
        request.setItems(items);

        assertEquals(1, validator.validate(request).size());
    }

    @Test
    void shouldAcceptValidTwoItemRequestAndNotExposeUserId() throws Exception {
        CreateOrderRequest request = validRequest();

        assertTrue(validator.validate(request).isEmpty());
        assertThrows(NoSuchFieldException.class,
            () -> CreateOrderRequest.class.getDeclaredField("userId"));
    }

    @Test
    void shouldProduceStableCanonicalHashForEquivalentRequest() {
        CreateOrderRequest first = validRequest();
        CreateOrderRequest second = validRequest();

        assertEquals(first.canonicalHash(), second.canonicalHash());

        second.getItems().get(0).setQuantity(3);
        assertNotEquals(first.canonicalHash(), second.canonicalHash());

        second = validRequest();
        second.setCouponId(88L);
        assertNotEquals(first.canonicalHash(), second.canonicalHash());
    }

    @Test
    void shouldRejectMissingPaymentAmountAndNonPositiveRefundAmount() {
        PayOrderRequest payment = new PayOrderRequest();
        payment.setPaymentNo("PAY-1");
        payment.setRequestId("REQ-PAY-1");

        RefundOrderRequest refund = new RefundOrderRequest();
        refund.setRefundNo("REF-1");
        refund.setRequestId("REQ-REF-1");
        refund.setRefundAmount(BigDecimal.ZERO);

        Set<?> paymentViolations = validator.validate(payment);
        Set<?> refundViolations = validator.validate(refund);
        assertEquals(1, paymentViolations.size());
        assertEquals(1, refundViolations.size());
    }

    private static CreateOrderRequest validRequest() {
        CreateOrderRequest request = new CreateOrderRequest();
        request.setRequestId("REQ-1");
        request.setChannel("MINI_APP");
        request.setAddress("No. 1 Test Road");
        request.setRemark("Leave at the desk");
        request.setItems(new ArrayList<>(List.of(
            validItem(1001L, 2, "10.00"),
            validItem(1002L, 1, "20.00")
        )));
        return request;
    }

    private static CreateOrderItemRequest validItem(Long productId, Integer quantity, String salePrice) {
        CreateOrderItemRequest item = new CreateOrderItemRequest();
        item.setProductId(productId);
        item.setProductName("Product-" + productId);
        item.setQuantity(quantity);
        item.setSalePrice(new BigDecimal(salePrice));
        return item;
    }
}
