package com.dev.order_inventory_backend.repository;

import com.dev.order_inventory_backend.dto.AdminProductSalesResponse;
import com.dev.order_inventory_backend.entity.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findByOrderId(Long orderId);

    @Query("""
            SELECT new com.dev.order_inventory_backend.dto.AdminProductSalesResponse(
                oi.product.id,
                oi.product.name,
                SUM(oi.quantity),
                SUM(oi.quantity * oi.unitPricePaise)
            )
            FROM OrderItem oi
            WHERE oi.order.status IN (
                'CONFIRMED',
                'PROCESSING',
                'SHIPPED',
                'DELIVERED'
            )
            GROUP BY oi.product.id, oi.product.name
            ORDER BY oi.product.id
            """)
    List<AdminProductSalesResponse> findProductSales();

    @Query("""
            SELECT SUM(oi.quantity * oi.unitPricePaise)
            FROM OrderItem oi
            WHERE oi.order.status IN (
                'CONFIRMED',
                'PROCESSING',
                'SHIPPED',
                'DELIVERED'
            )
            """)
    Long findTotalRevenue();
}