package com.dev.order_inventory_backend.controller;

import com.dev.order_inventory_backend.dto.AdminSalesResponse;
import com.dev.order_inventory_backend.service.AdminSalesService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/sales")
public class AdminSalesController {

    private final AdminSalesService adminSalesService;

    public AdminSalesController(AdminSalesService adminSalesService) {
        this.adminSalesService = adminSalesService;
    }

    @GetMapping
    public AdminSalesResponse getSales() {

        return new AdminSalesResponse(
                adminSalesService.getTotalRevenuePaise(),
                adminSalesService.getProductSales()
        );
    }
}