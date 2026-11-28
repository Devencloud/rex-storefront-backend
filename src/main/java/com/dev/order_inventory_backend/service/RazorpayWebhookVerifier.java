package com.dev.order_inventory_backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

@Component
public class RazorpayWebhookVerifier {

    private static final String ALGORITHM = "HmacSHA256";

    private final byte[] webhookSecret;

    public RazorpayWebhookVerifier(@Value("${razorpay.webhook-secret}") String webhookSecret) {
        this.webhookSecret = webhookSecret.getBytes(StandardCharsets.UTF_8);
    }

    // Razorpay signs the RAW request body: HMAC-SHA256(rawBody, webhookSecret) as hex,
    // and sends it in the X-Razorpay-Signature header.
    public boolean isValid(String rawBody, String signature) {
        if (rawBody == null || signature == null) {
            return false;
        }
        String expected = hmacHex(rawBody);
        // Constant-time comparison, same as the payment signature check
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }

    private String hmacHex(String data) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(webhookSecret, ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        }
    }
}