package com.alibaba.order.manager;

import com.alibaba.order.common.message.MessageStatus;
import com.alibaba.order.common.message.MessageEnvelope;
import com.alibaba.order.common.message.MessagePublisher;
import com.alibaba.order.common.message.MessageType;
import com.alibaba.order.common.message.ReliableMessageSender;
import com.alibaba.order.entity.LocalMessage;
import com.alibaba.order.mapper.LocalMessageMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class LocalReliableMessageSender implements ReliableMessageSender {
    private final LocalMessageMapper localMessageMapper;
    private final ObjectMapper objectMapper;
    private final MessagePublisher messagePublisher;

    @Override
    public void saveAndPublish(MessageType messageType, String businessKey, Object payload) {
        LocalMessage message = new LocalMessage();
        message.setMsgType(messageType.name());
        message.setBusinessKey(businessKey);
        message.setPayload(toJson(payload));
        message.setStatus(MessageStatus.INIT.getCode());
        message.setRetryCount(0);
        message.setNextRetryTime(LocalDateTime.now());
        message.setCreateTime(LocalDateTime.now());
        message.setUpdateTime(LocalDateTime.now());
        message.setDeleted(0);
        localMessageMapper.insert(message);
        publishAfterCommit(message);
    }

    @Override
    public int compensateFailedMessages(int limit) {
        int count = 0;
        for (LocalMessage message : localMessageMapper.selectRetryable(limit)) {
            publish(message);
            count++;
        }
        return count;
    }

    private void publish(LocalMessage message) {
        try {
            messagePublisher.publish(MessageEnvelope.builder()
                .messageId(message.getMsgId() == null ? null : String.valueOf(message.getMsgId()))
                .messageType(MessageType.valueOf(message.getMsgType()))
                .businessKey(message.getBusinessKey())
                .tenantId(message.getTenantId())
                .occurredAt(Instant.now())
                .payload(message.getPayload())
                .build());
            message.setStatus(MessageStatus.SENT.getCode());
            message.setLastError(null);
        } catch (RuntimeException ex) {
            message.setStatus(MessageStatus.FAILED.getCode());
            message.setRetryCount(message.getRetryCount() + 1);
            message.setNextRetryTime(LocalDateTime.now().plusMinutes(Math.min(30, message.getRetryCount() + 1L)));
            message.setLastError(ex.getMessage());
        }
        message.setUpdateTime(LocalDateTime.now());
        localMessageMapper.updateById(message);
    }

    private void publishAfterCommit(LocalMessage message) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            publish(message);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                publish(message);
            }
        });
    }

    private String toJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Message payload serialization failed", e);
        }
    }
}
