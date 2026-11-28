package com.dev.order_inventory_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

@Getter
@AllArgsConstructor
public class AdminSalesResponse {

    private Long totalRevenuePaise;
    private List<AdminProductSalesResponse> products;
}