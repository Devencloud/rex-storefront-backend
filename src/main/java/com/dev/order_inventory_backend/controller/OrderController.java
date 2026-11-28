package com.dev.order_inventory_backend.controller;

import com.dev.order_inventory_backend.dto.OrderDetailResponse;
import com.dev.order_inventory_backend.dto.OrderListResponse;
import com.dev.order_inventory_backend.dto.OrderStatusResponse;
import com.dev.order_inventory_backend.dto.PlaceOrderRequest;
import com.dev.order_inventory_backend.dto.PlaceOrderResponse;
import com.dev.order_inventory_backend.dto.VerifyPaymentRequest;
import com.dev.order_inventory_backend.service.OrderService;
import com.dev.order_inventory_backend.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final PaymentService paymentService;

    public OrderController(OrderService orderService, PaymentService paymentService) {
        this.orderService = orderService;
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<PlaceOrderResponse> placeOrder(
            @AuthenticationPrincipal Long userId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody PlaceOrderRequest request) {

        if (idempotencyKey.isBlank() || idempotencyKey.length() > 255) {
            return ResponseEntity.badRequest().build();
        }
        PlaceOrderResponse response = orderService.placeOrder(userId, request.getSelectedProductIds(), idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public OrderListResponse getOrders(@AuthenticationPrincipal Long userId) {
        return orderService.getOrders(userId);
    }

    @GetMapping("/{id}")
    public OrderDetailResponse getOrder(@AuthenticationPrincipal Long userId, @PathVariable Long id) {
        return orderService.getOrder(userId, id);
    }

    @PostMapping("/{id}/cancel")
    public OrderStatusResponse cancelOrder(@AuthenticationPrincipal Long userId, @PathVariable Long id) {
        return orderService.cancelOrder(userId, id);
    }

    @PostMapping("/{id}/verify-payment")
    public OrderStatusResponse verifyPayment(@AuthenticationPrincipal Long userId,
            @PathVariable Long id,
            @Valid @RequestBody VerifyPaymentRequest request) {
        return paymentService.verifyPayment(userId, id, request);
    }
}