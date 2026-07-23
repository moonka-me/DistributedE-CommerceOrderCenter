package com.alibaba.order.common.message;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class MessageStatusTest {
    @Test
    void shouldPreservePersistedStatusCodesWhenAddingWorkerStates() {
        assertEquals(0, MessageStatus.INIT.getCode());
        assertEquals(1, MessageStatus.SENT.getCode());
        assertEquals(2, MessageStatus.FAILED.getCode());
        assertNotEquals(MessageStatus.SENDING.getCode(), MessageStatus.SENT.getCode());
        assertNotEquals(MessageStatus.DEAD.getCode(), MessageStatus.FAILED.getCode());
    }
}
