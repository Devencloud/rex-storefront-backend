package com.dev.order_inventory_backend.service;

import com.dev.order_inventory_backend.entity.Order;
import com.dev.order_inventory_backend.entity.WebhookEvent;
import com.dev.order_inventory_backend.repository.OrderRepository;
import com.dev.order_inventory_backend.repository.WebhookEventRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.Optional;

@Slf4j
@Service
public class WebhookService {

    private final WebhookEventRepository webhookEventRepository;
    private final OrderRepository orderRepository;
    private final PaymentService paymentService;
    private final RefundService refundService; // NEW
    private final TransactionTemplate transactionTemplate;
    private final JsonMapper jsonMapper;

    public WebhookService(WebhookEventRepository webhookEventRepository,
            OrderRepository orderRepository,
            PaymentService paymentService,
            RefundService refundService, // NEW
            TransactionTemplate transactionTemplate,
            JsonMapper jsonMapper) {
        this.webhookEventRepository = webhookEventRepository;
        this.orderRepository = orderRepository;
        this.paymentService = paymentService;
        this.refundService = refundService; // NEW
        this.transactionTemplate = transactionTemplate;
        this.jsonMapper = jsonMapper;
    }

    // Returns true if this event was new and handled, false if it was a duplicate.
    // Deliberately NOT @Transactional: the duplicate-key error must be caught OUTSIDE the
    // transaction, because once the database rejects an insert, that transaction is dead.
    public boolean handle(String eventId, String rawBody) {
        JsonNode root = jsonMapper.readTree(rawBody);
        String eventType = root.path("event").asText("unknown");

        try {
            // One transaction: the event row and the order change commit together or not at all.
            // PaymentService.confirmPayment joins this transaction.
            transactionTemplate.executeWithoutResult(status -> {
                // Option B: save the event ID FIRST. If it already exists, the database refuses.
                WebhookEvent event = new WebhookEvent();
                event.setRazorpayEventId(eventId);
                event.setEventType(eventType);
                event.setProcessedAt(LocalDateTime.now());
                webhookEventRepository.saveAndFlush(event);

                processEvent(eventId, eventType, root);
            });
            return true;
        } catch (DataIntegrityViolationException e) {
            // Only a real duplicate if that event ID is actually in the table.
            // Any other integrity error must NOT be hidden as a "duplicate".
            if (webhookEventRepository.existsByRazorpayEventId(eventId)) {
                log.info("Webhook event {} already processed, ignoring", eventId);
                return false;
            }
            throw e;
        }
    }

    private void processEvent(String eventId, String eventType, JsonNode root) {
        if ("payment.captured".equals(eventType)) {
            JsonNode payment = root.path("payload").path("payment").path("entity");
            String razorpayOrderId = payment.path("order_id").asText("");
            String razorpayPaymentId = payment.path("id").asText("");

            if (razorpayOrderId.isBlank() || razorpayPaymentId.isBlank()) {
                log.warn("Webhook {}: payment.captured without order_id/payment id", eventId);
                return;
            }

            Optional<Long> orderId = orderRepository.findByRazorpayOrderId(razorpayOrderId).map(Order::getId);
            if (orderId.isEmpty()) {
                log.warn("Webhook {}: no order found for Razorpay order {}", eventId, razorpayOrderId);
                return;
            }

            String result = paymentService.confirmPayment(orderId.get(), razorpayPaymentId);

            if (PaymentService.NOT_PAYABLE.equals(result)) {
                log.error("LATE PAYMENT (webhook): order {} is no longer payable but Razorpay payment {} succeeded. Needs a refund.",
                        orderId.get(), razorpayPaymentId);
                // NEW: queue the refund inside this same transaction; RefundJob sends it to Razorpay
                refundService.recordLatePayment(orderId.get(), razorpayPaymentId);
            } else {
                log.info("Webhook {}: order {} -> {}", eventId, orderId.get(), result);
            }

        } else if ("payment.failed".equals(eventType)) {
            // A failed attempt changes nothing: the customer can retry within the 10-minute window
            log.info("Webhook {}: payment.failed, order left unchanged", eventId);

        } else {
            log.info("Webhook {}: event type {} ignored", eventId, eventType);
        }
    }
}