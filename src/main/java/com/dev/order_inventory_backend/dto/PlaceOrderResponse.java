package com.dev.order_inventory_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class PlaceOrderResponse {
    private Long orderId;
    private String status;
    private Long amount;
    private String currency;
    private String razorpayOrderId; 
    private LocalDateTime expiresAt;
}