package com.dev.order_inventory_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class AdminProductSalesResponse {

    private Long productId;
    private String productName;
    private Long quantitySold;
    private Long revenuePaise;
}