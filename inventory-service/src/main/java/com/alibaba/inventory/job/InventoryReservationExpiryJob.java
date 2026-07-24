package com.alibaba.inventory.job;

import com.alibaba.inventory.entity.InventoryReservation;
import com.alibaba.inventory.mapper.InventoryReservationMapper;
import com.alibaba.inventory.service.InventoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryReservationExpiryJob {
    private final InventoryReservationMapper reservationMapper;
    private final InventoryService inventoryService;

    @Scheduled(fixedDelayString = "${inventory.reservation.expiry.fixed-delay-ms:60000}")
    public void runScheduled() {
        runOnce(100);
    }

    public int runOnce(int limit) {
        if (limit <= 0) {
            return 0;
        }
        List<InventoryReservation> reservations = reservationMapper
            .selectExpiredReserved(LocalDateTime.now(), limit);
        int processed = 0;
        for (InventoryReservation reservation : reservations) {
            try {
                inventoryService.expireReservation(reservation.getReservationId());
                processed++;
            } catch (RuntimeException exception) {
                log.warn("Failed to expire inventory reservation {}",
                    reservation.getReservationId(), exception);
            }
        }
        return processed;
    }
}
