package com.dev.order_inventory_backend.scheduler;

import com.dev.order_inventory_backend.service.OrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class OrderExpiryJob {

    private final OrderService orderService;

    public OrderExpiryJob(OrderService orderService) {
        this.orderService = orderService;
    }

    // fixedDelay: the next run starts 60s AFTER the previous one finishes, so runs never overlap
    @Scheduled(fixedDelayString = "${app.order.expiry-check-ms}")
    public void expireOverdueOrders() {
        int expired = orderService.expireOverdueOrders();
        if (expired > 0) {
            log.info("Expired {} overdue order(s) and released their stock", expired);
        }
    }
}