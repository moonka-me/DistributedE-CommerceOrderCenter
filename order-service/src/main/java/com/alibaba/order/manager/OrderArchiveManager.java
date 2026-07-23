package com.alibaba.order.manager;

import com.alibaba.order.entity.Order;
import com.alibaba.order.entity.OrderArchive;
import com.alibaba.order.mapper.OrderArchiveMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class OrderArchiveManager {
    private final OrderArchiveMapper orderArchiveMapper;

    public void archive(Order order) {
        OrderArchive archive = new OrderArchive();
        archive.setOrderId(order.getOrderId());
        archive.setOrderNo(order.getOrderNo());
        archive.setTenantId(order.getTenantId());
        archive.setUserId(order.getUserId());
        archive.setChannel(order.getChannel());
        archive.setPayAmount(order.getPayAmount());
        archive.setStatus(order.getStatus());
        archive.setOrderCreateTime(order.getCreateTime());
        archive.setArchivedTime(LocalDateTime.now());
        archive.setCreateTime(LocalDateTime.now());
        archive.setUpdateTime(LocalDateTime.now());
        archive.setDeleted(0);
        orderArchiveMapper.insert(archive);
    }
}
