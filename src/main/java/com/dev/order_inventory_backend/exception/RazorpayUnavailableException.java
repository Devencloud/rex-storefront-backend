package com.dev.order_inventory_backend.exception;

// Outcome unknown (timeout, network error, 5xx, 429): Razorpay may have created the order,
// so the caller must NOT cancel our order
public class RazorpayUnavailableException extends RuntimeException {
    public RazorpayUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public RazorpayUnavailableException(String message) {
        super(message);
    }
}