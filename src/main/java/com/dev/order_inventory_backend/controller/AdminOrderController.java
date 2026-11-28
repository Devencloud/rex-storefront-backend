package com.dev.order_inventory_backend.controller;

import com.dev.order_inventory_backend.dto.AdminOrderListResponse;
import com.dev.order_inventory_backend.dto.OrderDetailResponse;
import com.dev.order_inventory_backend.dto.OrderStatusResponse;
import com.dev.order_inventory_backend.dto.UpdateOrderStatusRequest;
import com.dev.order_inventory_backend.service.AdminOrderService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/orders")
public class AdminOrderController {

    private final AdminOrderService adminOrderService;

    public AdminOrderController(AdminOrderService adminOrderService) {
        this.adminOrderService = adminOrderService;
    }

    @GetMapping
    public AdminOrderListResponse getAllOrders() {
        return adminOrderService.getAllOrders();
    }

    @GetMapping("/{id}")
    public OrderDetailResponse getOrder(@PathVariable Long id) {
        return adminOrderService.getOrder(id);
    }

    @PatchMapping("/{id}/status")
    public OrderStatusResponse updateStatus(@PathVariable Long id,
                                            @Valid @RequestBody UpdateOrderStatusRequest request) {
        return adminOrderService.updateStatus(id, request.getStatus());
    }
}