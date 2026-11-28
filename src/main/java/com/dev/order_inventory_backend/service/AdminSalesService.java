package com.dev.order_inventory_backend.service;

import com.dev.order_inventory_backend.dto.AdminProductSalesResponse;
import com.dev.order_inventory_backend.repository.OrderItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AdminSalesService {

    private final OrderItemRepository orderItemRepository;

    public AdminSalesService(OrderItemRepository orderItemRepository) {
        this.orderItemRepository = orderItemRepository;
    }

    @Transactional(readOnly = true)
    public List<AdminProductSalesResponse> getProductSales() {
        return orderItemRepository.findProductSales();
    }

    @Transactional(readOnly = true)
    public Long getTotalRevenuePaise() {
        Long revenue = orderItemRepository.findTotalRevenue();

        return revenue != null ? revenue : 0L;
    }
}