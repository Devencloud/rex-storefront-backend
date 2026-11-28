package com.dev.order_inventory_backend.service;

import com.dev.order_inventory_backend.dto.OrderStatusResponse;
import com.dev.order_inventory_backend.dto.VerifyPaymentRequest;
import com.dev.order_inventory_backend.entity.CartItem;
import com.dev.order_inventory_backend.entity.Order;
import com.dev.order_inventory_backend.repository.CartItemRepository;
import com.dev.order_inventory_backend.repository.OrderItemRepository;
import com.dev.order_inventory_backend.repository.OrderRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PaymentService {

    // Results of confirmPayment (plain Strings, no enums)
    public static final String CONFIRMED = "CONFIRMED"; // this call won the compare-and-set
    public static final String ALREADY_PAID = "ALREADY_PAID"; // someone else already confirmed it
    public static final String NOT_PAYABLE = "NOT_PAYABLE"; // order is EXPIRED or CANCELLED

    private static final Set<String> PAID_STATUSES = Set.of("CONFIRMED", "PROCESSING", "SHIPPED", "DELIVERED");

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final CartItemRepository cartItemRepository;
    private final RazorpaySignatureVerifier signatureVerifier;
    private final TransactionTemplate transactionTemplate;
    private final RefundService refundService; // NEW

    public PaymentService(OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            CartItemRepository cartItemRepository,
            RazorpaySignatureVerifier signatureVerifier,
            TransactionTemplate transactionTemplate,
            RefundService refundService) { // NEW
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.cartItemRepository = cartItemRepository;
        this.signatureVerifier = signatureVerifier;
        this.transactionTemplate = transactionTemplate;
        this.refundService = refundService; // NEW
    }

    // The browser-callback path. Deliberately NOT @Transactional: the checks come
    // first,
    // and only confirmPayment opens a transaction.
    public OrderStatusResponse verifyPayment(Long userId, Long orderId, VerifyPaymentRequest request) {
        // Ownership check: an order that isn't yours looks exactly like one that
        // doesn't exist
        Order order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

        // The payment must belong to THIS order's Razorpay order
        if (order.getRazorpayOrderId() == null
                || !order.getRazorpayOrderId().equals(request.getRazorpayOrderId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment does not belong to this order");
        }

        // Never trust the browser's claim: only a valid signature counts
        if (!signatureVerifier.isValid(request.getRazorpayOrderId(),
                request.getRazorpayPaymentId(), request.getRazorpaySignature())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid payment signature");
        }

        String result = confirmPayment(orderId, request.getRazorpayPaymentId());

        if (NOT_PAYABLE.equals(result)) {
            log.error("LATE PAYMENT: order {} is no longer payable but Razorpay payment {} succeeded. Needs a refund.",
                    orderId, request.getRazorpayPaymentId());
            // NEW: queue the refund; RefundJob sends it to Razorpay
            refundService.recordLatePayment(orderId, request.getRazorpayPaymentId());
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This order expired or was cancelled before the payment could be applied");
        }

        String currentStatus = orderRepository.findById(orderId).map(Order::getStatus).orElse("CONFIRMED");
        return new OrderStatusResponse("Payment verified", orderId, currentStatus);
    }

    // The ONE place an order becomes paid. It needs no logged-in user, so the
    // webhook can call it too.
    // Joins an existing transaction if the caller has one open (the webhook will).
    public String confirmPayment(Long orderId, String razorpayPaymentId) {
        return transactionTemplate.execute(status -> {
            // Compare-and-set: only one caller can move the order out of PENDING_PAYMENT
            int won = orderRepository.transition(orderId, "PENDING_PAYMENT", "CONFIRMED");

            Order order = orderRepository.findById(orderId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

            if (won == 1) {
                order.setRazorpayPaymentId(razorpayPaymentId);
                removePurchasedItemsFromCart(order);
                return CONFIRMED;
            }
            return PAID_STATUSES.contains(order.getStatus()) ? ALREADY_PAID : NOT_PAYABLE;
        });
    }

    // Stock was already deducted at Place Order, so only the cart needs cleaning
    // here
    private void removePurchasedItemsFromCart(Order order) {
        Set<Long> purchasedProductIds = orderItemRepository.findByOrderId(order.getId()).stream()
                .map(oi -> oi.getProduct().getId())
                .collect(Collectors.toSet());

        List<CartItem> toRemove = cartItemRepository.findByUserId(order.getUser().getId()).stream()
                .filter(ci -> purchasedProductIds.contains(ci.getProduct().getId()))
                .toList();

        cartItemRepository.deleteAll(toRemove);
    }
}