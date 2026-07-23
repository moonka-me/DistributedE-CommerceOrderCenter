package com.alibaba.order.job;

import com.alibaba.order.common.message.ReliableMessageSender;
import com.alibaba.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderCompensationJob {
    private final OrderService orderService;
    private final ReliableMessageSender reliableMessageSender;

    @Scheduled(fixedDelay = 60_000)
    public void closeTimeoutOrders() {
        int closed = orderService.closeTimeoutOrders(100);
        if (closed > 0) {
            log.info("Closed timeout orders: count={}", closed);
        }
    }

    @Scheduled(fixedDelay = 30_000)
    public void compensateMessages() {
        int count = reliableMessageSender.compensateFailedMessages(100);
        if (count > 0) {
            log.info("Compensated reliable messages: count={}", count);
        }
    }
}
