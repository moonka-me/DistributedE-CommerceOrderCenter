package com.alibaba.order.manager;

import com.alibaba.order.common.message.MessagePublisher;
import com.alibaba.order.common.message.MessageEnvelope;
import com.alibaba.order.common.message.MessageStatus;
import com.alibaba.order.common.message.MessageType;
import com.alibaba.order.entity.LocalMessage;
import com.alibaba.order.mapper.LocalMessageMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocalReliableMessageSenderTest {
    private final LocalMessageMapper localMessageMapper = mock(LocalMessageMapper.class);
    private final MessagePublisher messagePublisher = mock(MessagePublisher.class);

    private LocalReliableMessageSender sender;

    @BeforeEach
    void setUp() {
        sender = new LocalReliableMessageSender(localMessageMapper, new ObjectMapper(), messagePublisher);
    }

    @Test
    void shouldInsertMessageAndMarkSentWhenPublishSucceeds() {
        sender.saveAndPublish(MessageType.ORDER_CREATED, "ORD-1", Map.of("orderNo", "ORD-1"));

        ArgumentCaptor<LocalMessage> insertedCaptor = ArgumentCaptor.forClass(LocalMessage.class);
        ArgumentCaptor<LocalMessage> updatedCaptor = ArgumentCaptor.forClass(LocalMessage.class);
        verify(localMessageMapper).insert(insertedCaptor.capture());
        verify(localMessageMapper).updateById(updatedCaptor.capture());
        ArgumentCaptor<MessageEnvelope> envelopeCaptor = ArgumentCaptor.forClass(MessageEnvelope.class);
        verify(messagePublisher).publish(envelopeCaptor.capture());
        assertEquals(MessageType.ORDER_CREATED, envelopeCaptor.getValue().getMessageType());
        assertEquals("ORD-1", envelopeCaptor.getValue().getBusinessKey());

        LocalMessage inserted = insertedCaptor.getValue();
        assertNotNull(inserted.getMessageId());
        assertEquals("ORDER_CREATED:ORD-1", inserted.getDedupKey());
        assertEquals("ORDER_CREATED", inserted.getDestination());
        assertEquals(0L, inserted.getAggregateVersion());
        assertEquals(0, inserted.getVersion());
        assertEquals(MessageType.ORDER_CREATED.name(), inserted.getMsgType());
        assertEquals("ORD-1", inserted.getBusinessKey());
        assertEquals(inserted.getMessageId(), envelopeCaptor.getValue().getMessageId());
        assertEquals(MessageStatus.SENT.getCode(), updatedCaptor.getValue().getStatus());
        assertEquals(0, updatedCaptor.getValue().getRetryCount());
        assertNull(updatedCaptor.getValue().getLastError());
    }

    @Test
    void shouldPublishEnvelopeThroughNewMessageContract() {
        sender.saveAndPublish(MessageType.ORDER_CREATED, "ORD-1", Map.of("orderNo", "ORD-1"));

        ArgumentCaptor<MessageEnvelope> envelopeCaptor = ArgumentCaptor.forClass(MessageEnvelope.class);
        verify(messagePublisher).publish(envelopeCaptor.capture());
        assertEquals(MessageType.ORDER_CREATED, envelopeCaptor.getValue().getMessageType());
        assertEquals("ORD-1", envelopeCaptor.getValue().getBusinessKey());
        assertEquals("{\"orderNo\":\"ORD-1\"}", envelopeCaptor.getValue().getPayload());
    }

    @Test
    void shouldPublishOnlyAfterTransactionCommitWhenSynchronizationActive() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            sender.saveAndPublish(MessageType.ORDER_CREATED, "ORD-1", Map.of("orderNo", "ORD-1"));

            verify(localMessageMapper).insert(any(LocalMessage.class));
            verify(messagePublisher, never()).publish(any(MessageEnvelope.class));
            verify(localMessageMapper, never()).updateById(any(LocalMessage.class));

            List<TransactionSynchronization> synchronizations =
                TransactionSynchronizationManager.getSynchronizations();
            assertEquals(1, synchronizations.size());

            synchronizations.get(0).afterCommit();

            verify(messagePublisher).publish(any(MessageEnvelope.class));
            verify(localMessageMapper).updateById(any(LocalMessage.class));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void shouldMarkFailedAndScheduleRetryWhenPublishFails() {
        doThrow(new RuntimeException("mq unavailable"))
            .when(messagePublisher).publish(any(MessageEnvelope.class));

        sender.saveAndPublish(MessageType.ORDER_CREATED, "ORD-1", Map.of("orderNo", "ORD-1"));

        ArgumentCaptor<LocalMessage> updatedCaptor = ArgumentCaptor.forClass(LocalMessage.class);
        verify(localMessageMapper).updateById(updatedCaptor.capture());

        LocalMessage updated = updatedCaptor.getValue();
        assertEquals(MessageStatus.FAILED.getCode(), updated.getStatus());
        assertEquals(1, updated.getRetryCount());
        assertEquals("mq unavailable", updated.getLastError());
        assertNotNull(updated.getNextRetryTime());
    }

    @Test
    void shouldCompensateRetryableMessages() {
        LocalMessage failed = new LocalMessage();
        failed.setMsgType(MessageType.PAYMENT_PAID.name());
        failed.setBusinessKey("ORD-1");
        failed.setPayload("{\"orderNo\":\"ORD-1\"}");
        failed.setStatus(MessageStatus.FAILED.getCode());
        failed.setRetryCount(2);
        when(localMessageMapper.selectRetryable(100)).thenReturn(List.of(failed));

        int count = sender.compensateFailedMessages(100);

        assertEquals(1, count);
        ArgumentCaptor<MessageEnvelope> envelopeCaptor = ArgumentCaptor.forClass(MessageEnvelope.class);
        verify(messagePublisher).publish(envelopeCaptor.capture());
        assertEquals(MessageType.PAYMENT_PAID, envelopeCaptor.getValue().getMessageType());
        assertEquals("ORD-1", envelopeCaptor.getValue().getBusinessKey());
        assertEquals("{\"orderNo\":\"ORD-1\"}", envelopeCaptor.getValue().getPayload());
        verify(localMessageMapper, times(1)).updateById(failed);
        assertEquals(MessageStatus.SENT.getCode(), failed.getStatus());
        assertNull(failed.getLastError());
    }
}
