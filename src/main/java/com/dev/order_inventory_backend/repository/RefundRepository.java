package com.dev.order_inventory_backend.repository;

import com.dev.order_inventory_backend.entity.Refund;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RefundRepository extends JpaRepository<Refund, Long> {

    Optional<Refund> findByRazorpayPaymentId(String razorpayPaymentId);

    List<Refund> findByStatus(String status);
}