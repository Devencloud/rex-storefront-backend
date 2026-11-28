package com.dev.order_inventory_backend.exception;

// Razorpay clearly refused the request (4xx): nothing was created, safe to cancel our order
public class RazorpayRejectedException extends RuntimeException {
    public RazorpayRejectedException(String message, Throwable cause) {
        super(message, cause);
    }
}