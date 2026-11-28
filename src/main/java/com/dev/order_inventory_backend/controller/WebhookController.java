package com.dev.order_inventory_backend.controller;

import com.dev.order_inventory_backend.service.RazorpayWebhookVerifier;
import com.dev.order_inventory_backend.service.WebhookService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/webhooks")
public class WebhookController {

    private final RazorpayWebhookVerifier webhookVerifier;
    private final WebhookService webhookService;

    public WebhookController(RazorpayWebhookVerifier webhookVerifier, WebhookService webhookService) {
        this.webhookVerifier = webhookVerifier;
        this.webhookService = webhookService;
    }

    @PostMapping("/razorpay")
    public ResponseEntity<Void> handleRazorpay(
            @RequestBody String rawBody,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId) {

        if (!webhookVerifier.isValid(rawBody, signature)) {
            log.warn("Rejected webhook: invalid or missing signature");
            return ResponseEntity.status(401).build();
        }
        if (eventId == null || eventId.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        // Both "new" and "duplicate" return 200, so Razorpay stops retrying either way
        webhookService.handle(eventId, rawBody);
        return ResponseEntity.ok().build();
    }
}