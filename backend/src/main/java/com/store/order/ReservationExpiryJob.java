package com.store.order;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReservationExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(ReservationExpiryJob.class);

    private final OrderService orderService;

    public ReservationExpiryJob(OrderService orderService) {
        this.orderService = orderService;
    }

    @Scheduled(fixedDelayString = "120000")
    public void releaseExpiredStockReservations() {
        try {
            orderService.releaseExpiredReservations();
        } catch (Exception ex) {
            log.error("Failed releasing expired stock reservations: {}", ex.getMessage());
        }
    }
}
