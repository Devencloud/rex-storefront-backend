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
public class RazorpaySignatureVerifier {

    private static final String ALGORITHM = "HmacSHA256";

    private final byte[] keySecret;

    public RazorpaySignatureVerifier(@Value("${razorpay.key-secret}") String keySecret) {
        this.keySecret = keySecret.getBytes(StandardCharsets.UTF_8);
    }

    // Checks the signature the checkout returned: HMAC-SHA256("orderId|paymentId", keySecret) as hex
    public boolean isValid(String razorpayOrderId, String razorpayPaymentId, String signature) {
        if (razorpayOrderId == null || razorpayPaymentId == null || signature == null) {
            return false;
        }
        String expected = hmacHex(razorpayOrderId + "|" + razorpayPaymentId);
        // Constant-time comparison, so the check can't leak how many characters matched
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }

    private String hmacHex(String data) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(keySecret, ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        }
    }
}