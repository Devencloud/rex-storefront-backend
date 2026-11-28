package com.dev.order_inventory_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class AdminOrderSummaryResponse {
    private Long orderId;
    private String userEmail;
    private String status;
    private Long totalPaise;
    private LocalDateTime createdAt;
    private LocalDateTime expiresAt;
}