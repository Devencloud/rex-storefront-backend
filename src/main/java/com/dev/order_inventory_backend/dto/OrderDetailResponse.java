package com.dev.order_inventory_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class OrderDetailResponse {
    private Long orderId;
    private String status;
    private Long totalPaise;
    private LocalDateTime createdAt;
    private LocalDateTime expiresAt;
    private String razorpayOrderId;
    private List<OrderItemResponse> items;
}