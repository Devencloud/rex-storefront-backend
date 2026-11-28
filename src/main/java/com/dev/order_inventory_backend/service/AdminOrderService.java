package com.dev.order_inventory_backend.service;

import com.dev.order_inventory_backend.dto.AdminOrderListResponse;
import com.dev.order_inventory_backend.dto.AdminOrderSummaryResponse;
import com.dev.order_inventory_backend.dto.OrderDetailResponse;
import com.dev.order_inventory_backend.dto.OrderItemResponse;
import com.dev.order_inventory_backend.dto.OrderStatusResponse;
import com.dev.order_inventory_backend.entity.Order;
import com.dev.order_inventory_backend.repository.OrderItemRepository;
import com.dev.order_inventory_backend.repository.OrderRepository;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Service
public class AdminOrderService {

    // new status -> the status the order must have right now.
    // PENDING_PAYMENT, CANCELLED and EXPIRED never appear here, so admins can't touch those orders.
    private static final Map<String, String> REQUIRED_CURRENT = Map.of(
            "PROCESSING", "CONFIRMED",
            "SHIPPED", "PROCESSING",
            "DELIVERED", "SHIPPED");

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;

    public AdminOrderService(OrderRepository orderRepository, OrderItemRepository orderItemRepository) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
    }

    // Runs in one read-only transaction, so the lazy user relation can be read for the email
    @Transactional(readOnly = true)
    public AdminOrderListResponse getAllOrders() {
        List<AdminOrderSummaryResponse> orders = orderRepository
                .findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream()
                .map(o -> new AdminOrderSummaryResponse(o.getId(), o.getUser().getEmail(), o.getStatus(),
                        o.getTotalPaise(), o.getCreatedAt(), o.getExpiresAt()))
                .toList();
        return new AdminOrderListResponse(orders);
    }

    @Transactional(readOnly = true)
    public OrderDetailResponse getOrder(Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

        // Prices come from the snapshot saved on the order item
        List<OrderItemResponse> items = orderItemRepository.findByOrderId(orderId).stream()
                .map(oi -> new OrderItemResponse(oi.getProduct().getId(), oi.getProduct().getName(),
                        oi.getQuantity(), oi.getUnitPricePaise()))
                .toList();

        return new OrderDetailResponse(order.getId(), order.getStatus(), order.getTotalPaise(),
                order.getCreatedAt(), order.getExpiresAt(), order.getRazorpayOrderId(), items);
    }

    // Admin only moves paid orders forward (mock delivery), so stock is never touched here
    @Transactional
    public OrderStatusResponse updateStatus(Long orderId, String newStatus) {
        String requiredCurrent = newStatus == null ? null : REQUIRED_CURRENT.get(newStatus);
        if (requiredCurrent == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Status must be PROCESSING, SHIPPED or DELIVERED");
        }

        orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

        // Compare-and-set: succeeds only if the order is in exactly the required current status
        int won = orderRepository.transition(orderId, requiredCurrent, newStatus);
        if (won == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Order cannot be moved to " + newStatus + " from its current status");
        }

        return new OrderStatusResponse("Order status updated", orderId, newStatus);
    }
}