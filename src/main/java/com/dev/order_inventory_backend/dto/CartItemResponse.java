package com.dev.order_inventory_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class CartItemResponse {
    private Long productId;
    private String name;
    private String imageUrl;
    private Long unitPricePaise;
    private Integer quantity;
    private Long lineTotalPaise;
    private boolean available;
}