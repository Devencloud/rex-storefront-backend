package com.dev.order_inventory_backend.repository;

import com.dev.order_inventory_backend.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {
    List<Order> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<Order> findByIdAndUserId(Long id, Long userId);

    Optional<Order> findByUserIdAndIdempotencyKey(Long userId, String idempotencyKey);
    Optional<Order> findByRazorpayOrderId(String razorpayOrderId);

    // Used by the expiry job: orders still unpaid whose time has run out
    List<Order> findByStatusAndExpiresAtBefore(String status, LocalDateTime time);

    // Returns 1 if this caller changed the status, 0 if the order was no longer in
    // the expected status
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Order o SET o.status = :newStatus WHERE o.id = :id AND o.status = :expected")
    int transition(@Param("id") Long id,
            @Param("expected") String expected,
            @Param("newStatus") String newStatus);

    // Saves the Razorpay order id only if none is saved yet (safe if two requests race)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Order o SET o.razorpayOrderId = :razorpayOrderId WHERE o.id = :id AND o.razorpayOrderId IS NULL")
    int attachRazorpayOrderId(@Param("id") Long id,
            @Param("razorpayOrderId") String razorpayOrderId);
}