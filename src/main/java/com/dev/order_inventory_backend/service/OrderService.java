package com.dev.order_inventory_backend.service;

import com.dev.order_inventory_backend.dto.OrderDetailResponse;
import com.dev.order_inventory_backend.dto.OrderItemResponse;
import com.dev.order_inventory_backend.dto.OrderListResponse;
import com.dev.order_inventory_backend.dto.OrderStatusResponse;
import com.dev.order_inventory_backend.dto.OrderSummaryResponse;
import com.dev.order_inventory_backend.dto.PlaceOrderResponse;
import com.dev.order_inventory_backend.entity.CartItem;
import com.dev.order_inventory_backend.entity.Order;
import com.dev.order_inventory_backend.entity.OrderItem;
import com.dev.order_inventory_backend.entity.Product;
import com.dev.order_inventory_backend.exception.OutOfStockException;
import com.dev.order_inventory_backend.exception.RazorpayRejectedException;
import com.dev.order_inventory_backend.exception.RazorpayUnavailableException;
import com.dev.order_inventory_backend.exception.StockIssue;
import com.dev.order_inventory_backend.repository.CartItemRepository;
import com.dev.order_inventory_backend.repository.OrderItemRepository;
import com.dev.order_inventory_backend.repository.OrderRepository;
import com.dev.order_inventory_backend.repository.ProductRepository;
import com.dev.order_inventory_backend.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
public class OrderService {

    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final UserRepository userRepository;
    private final TransactionTemplate transactionTemplate;
    private final RazorpayClient razorpayClient;
    private final long expiryMinutes;

    public OrderService(CartItemRepository cartItemRepository,
            ProductRepository productRepository,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            UserRepository userRepository,
            TransactionTemplate transactionTemplate,
            RazorpayClient razorpayClient,
            @Value("${app.order.expiry-minutes}") long expiryMinutes) {
        this.cartItemRepository = cartItemRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.userRepository = userRepository;
        this.transactionTemplate = transactionTemplate;
        this.razorpayClient = razorpayClient;
        this.expiryMinutes = expiryMinutes;
    }

    // Deliberately NOT @Transactional: transaction 1 (stock hold + order) is opened
    // explicitly below and committed BEFORE any Razorpay call is made
    public PlaceOrderResponse placeOrder(Long userId, List<Long> selectedProductIds, String idempotencyKey) {
        Optional<Order> existing = orderRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
        if (existing.isPresent()) {
            return resumePayment(existing.get());
        }

        Order order;
        try {
            order = transactionTemplate.execute(
                    status -> createPendingOrder(userId, selectedProductIds, idempotencyKey));
        } catch (DataIntegrityViolationException e) {
            // Two requests with the same key arrived together; the unique index let one
            // win.
            // This request's transaction rolled back, including its stock hold.
            Order winner = orderRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey)
                    .orElseThrow(() -> e);
            return resumePayment(winner);
        }

        // Outside any transaction: the order and stock hold are already committed
        return toResponse(attachRazorpayOrder(order, false));
    }

    // A repeat request with the same Idempotency-Key. If the earlier attempt never
    // got a
    // Razorpay order id (timeout / crash), finish that job now; otherwise just
    // return the order.
    private PlaceOrderResponse resumePayment(Order order) {
        if ("PENDING_PAYMENT".equals(order.getStatus()) && order.getRazorpayOrderId() == null) {
            return toResponse(attachRazorpayOrder(order, true));
        }
        return toResponse(order);
    }

    // Gets a Razorpay order id for our order and saves it. Never runs inside a
    // transaction.
    private Order attachRazorpayOrder(Order order, boolean lookupFirst) {
        String receipt = "order-" + order.getId();
        String razorpayOrderId;
        try {
            razorpayOrderId = obtainRazorpayOrderId(order, receipt, lookupFirst);
        } catch (RazorpayRejectedException e) {
            // Razorpay clearly refused and no order exists there: safe to cancel and give
            // the stock back
            log.error("Razorpay refused order {}: {}", order.getId(), e.getMessage());
            cancelAfterRazorpayRejection(order.getId());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Could not start the payment. The order was cancelled, please try again.");
        } catch (RazorpayUnavailableException e) {
            // Outcome unknown: do NOT cancel. The order stays PENDING_PAYMENT and the
            // expiry job cleans up.
            log.warn("Razorpay outcome unknown for order {}: {}", order.getId(), e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The payment service is not responding. Your order is saved, retry in a moment.");
        }

        transactionTemplate.executeWithoutResult(
                status -> orderRepository.attachRazorpayOrderId(order.getId(), razorpayOrderId));

        // Reload, because the order may have been cancelled or expired while Razorpay
        // was being called
        return orderRepository.findById(order.getId()).orElse(order);
    }

    private String obtainRazorpayOrderId(Order order, String receipt, boolean lookupFirst) {
        if (lookupFirst) {
            Optional<String> found;
            try {
                found = razorpayClient.findOrderIdByReceipt(receipt);
            } catch (RazorpayRejectedException e) {
                // A refused lookup tells us nothing about whether the order exists: treat as
                // unknown
                throw new RazorpayUnavailableException("Razorpay order lookup was refused: " + e.getMessage(), e);
            }
            if (found.isPresent()) {
                return found.get();
            }
        }

        try {
            return razorpayClient.createOrder(order.getTotalPaise(), receipt);
        } catch (RazorpayRejectedException e) {
            // The refusal may just mean "this receipt already exists" (two requests raced).
            // Reuse that order instead of cancelling. If a failure happens here, it is
            // treated as unknown.
            Optional<String> found = razorpayClient.findOrderIdByReceipt(receipt);
            if (found.isPresent()) {
                return found.get();
            }
            throw e;
        }
    }

    // Compensating transaction: same compare-and-set as every other cancel, stock
    // released only by the winner
    private void cancelAfterRazorpayRejection(Long orderId) {
        transactionTemplate.executeWithoutResult(status -> {
            int won = orderRepository.transition(orderId, "PENDING_PAYMENT", "CANCELLED");
            if (won == 1) {
                releaseStockFor(orderId);
            }
        });
    }

    // ---- NEW: cancel ----
    @Transactional
    public OrderStatusResponse cancelOrder(Long userId, Long orderId) {
        // Ownership check: an order that isn't yours looks exactly like one that
        // doesn't exist
        orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

        // Compare-and-set: only one caller can move the order out of PENDING_PAYMENT
        int won = orderRepository.transition(orderId, "PENDING_PAYMENT", "CANCELLED");
        if (won == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order can no longer be cancelled");
        }

        releaseStockFor(orderId); // reached only by the winner, in the same transaction
        return new OrderStatusResponse("Order cancelled successfully", orderId, "CANCELLED");
    }

    // ---- NEW: history ----
    @Transactional(readOnly = true)
    public OrderListResponse getOrders(Long userId) {
        List<OrderSummaryResponse> orders = orderRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(o -> new OrderSummaryResponse(o.getId(), o.getStatus(), o.getTotalPaise(),
                        o.getCreatedAt(), o.getExpiresAt()))
                .toList();
        return new OrderListResponse(orders);
    }

    // ---- NEW: details ----
    @Transactional(readOnly = true)
    public OrderDetailResponse getOrder(Long userId, Long orderId) {
        Order order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

        // Prices come from the snapshot saved on the order item, not from the current
        // product price
        List<OrderItemResponse> items = orderItemRepository.findByOrderId(orderId).stream()
                .map(oi -> new OrderItemResponse(oi.getProduct().getId(), oi.getProduct().getName(),
                        oi.getQuantity(), oi.getUnitPricePaise()))
                .toList();

        return new OrderDetailResponse(order.getId(), order.getStatus(), order.getTotalPaise(),
                order.getCreatedAt(), order.getExpiresAt(), order.getRazorpayOrderId(), items);
    }

    // ---- NEW: expiry ----
    // Called by the scheduled job. Deliberately NOT @Transactional: each order gets
    // its own transaction below, so one order failing cannot undo the others.
    public int expireOverdueOrders() {
        int expired = 0;
        List<Order> overdue = orderRepository.findByStatusAndExpiresAtBefore("PENDING_PAYMENT", LocalDateTime.now());

        for (Order o : overdue) {
            Boolean won = transactionTemplate.execute(status -> {
                // Compare-and-set: only expire if it is still PENDING_PAYMENT right now
                int updated = orderRepository.transition(o.getId(), "PENDING_PAYMENT", "EXPIRED");
                if (updated == 0) {
                    return false; // paid or cancelled in the meantime: leave it alone
                }
                releaseStockFor(o.getId()); // reached only by the winner, in the same transaction
                return true;
            });
            if (Boolean.TRUE.equals(won)) {
                expired++;
            }
        }
        return expired;
    }

    // The ONLY place stock is released. Call it only right after winning a
    // transition out of PENDING_PAYMENT.
    private void releaseStockFor(Long orderId) {
        for (OrderItem oi : orderItemRepository.findByOrderId(orderId)) {
            productRepository.releaseStock(oi.getProduct().getId(), oi.getQuantity());
        }
    }

    // Runs inside one database transaction
    private Order createPendingOrder(Long userId, List<Long> selectedProductIds, String idempotencyKey) {
        Set<Long> selected = new HashSet<>(selectedProductIds);

        // Sorted by product id, so two overlapping carts always lock rows in the same
        // order (no deadlock)
        List<CartItem> cartItems = cartItemRepository.findByUserId(userId).stream()
                .filter(ci -> selected.contains(ci.getProduct().getId()))
                .sorted(Comparator.comparing(ci -> ci.getProduct().getId()))
                .toList();

        if (cartItems.size() != selected.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Some selected products are not in your cart");
        }

        List<StockIssue> issues = new ArrayList<>();
        long total = 0;

        for (CartItem ci : cartItems) {
            Product p = ci.getProduct();
            int updated = productRepository.holdStock(p.getId(), ci.getQuantity());
            if (updated == 0) {
                issues.add(new StockIssue(p.getId(), p.getName(),
                        p.isActive() ? "OUT_OF_STOCK" : "UNAVAILABLE"));
            } else {
                total += p.getPricePaise() * ci.getQuantity();
            }
        }

        // Any failure rolls back every hold made above: all or nothing
        if (!issues.isEmpty()) {
            throw new OutOfStockException(issues);
        }

        Order order = new Order();
        order.setUser(userRepository.getReferenceById(userId));
        order.setStatus("PENDING_PAYMENT");
        order.setTotalPaise(total);
        order.setIdempotencyKey(idempotencyKey);
        order.setExpiresAt(LocalDateTime.now().plusMinutes(expiryMinutes));
        order = orderRepository.saveAndFlush(order);

        List<OrderItem> orderItems = new ArrayList<>();
        for (CartItem ci : cartItems) {
            OrderItem oi = new OrderItem();
            oi.setOrder(order);
            oi.setProduct(ci.getProduct());
            oi.setQuantity(ci.getQuantity());
            oi.setUnitPricePaise(ci.getProduct().getPricePaise()); // price snapshot
            orderItems.add(oi);
        }
        orderItemRepository.saveAll(orderItems);

        return order;
    }

    private PlaceOrderResponse toResponse(Order order) {
        return new PlaceOrderResponse(order.getId(), order.getStatus(), order.getTotalPaise(),
                "INR", order.getRazorpayOrderId(), order.getExpiresAt());
    }
}