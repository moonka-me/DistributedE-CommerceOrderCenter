package com.alibaba.order.common.message;

public interface ReliableMessageSender {
    void saveAndPublish(MessageType messageType, String businessKey, Object payload);

    int compensateFailedMessages(int limit);
}
