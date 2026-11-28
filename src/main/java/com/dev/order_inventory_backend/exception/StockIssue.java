package com.dev.order_inventory_backend.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class StockIssue {
    private Long productId;
    private String name;
    private String reason; // OUT_OF_STOCK or UNAVAILABLE
}