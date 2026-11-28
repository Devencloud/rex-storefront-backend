package com.dev.order_inventory_backend.scheduler;

import com.dev.order_inventory_backend.service.RefundService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class RefundJob {

    private final RefundService refundService;

    public RefundJob(RefundService refundService) {
        this.refundService = refundService;
    }

    // fixedDelay: runs never overlap, same pattern as OrderExpiryJob
    @Scheduled(fixedDelayString = "${app.refund.retry-ms}")
    public void processPendingRefunds() {
        refundService.processPendingRefunds();
    }
}