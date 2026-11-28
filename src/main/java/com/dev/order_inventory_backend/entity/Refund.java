package com.dev.order_inventory_backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "refunds")
@Getter
@Setter
@NoArgsConstructor
public class Refund {

    // Plain Strings, no enums
    public static final String PENDING = "PENDING";       // row saved, Razorpay not asked yet (or call unsure)
    public static final String PROCESSED = "PROCESSED";   // Razorpay accepted the refund
    public static final String FAILED = "FAILED";         // Razorpay rejected it; needs a manual look

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private Order order;

    // UNIQUE: the database itself refuses a second refund row for the same payment
    @Column(name = "razorpay_payment_id", nullable = false, unique = true)
    private String razorpayPaymentId;

    @Column(name = "amount_paise", nullable = false)
    private Long amountPaise;

    @Column(nullable = false, length = 30)
    private String status;

    // Empty until Razorpay replies
    @Column(name = "razorpay_refund_id")
    private String razorpayRefundId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}