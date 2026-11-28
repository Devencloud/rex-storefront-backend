package com.dev.order_inventory_backend.repository;

import com.dev.order_inventory_backend.entity.WebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WebhookEventRepository extends JpaRepository<WebhookEvent, Long> {

    boolean existsByRazorpayEventId(String razorpayEventId);
}