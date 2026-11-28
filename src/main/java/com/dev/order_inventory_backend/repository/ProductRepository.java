package com.dev.order_inventory_backend.repository;

import com.dev.order_inventory_backend.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {
    List<Product> findByActiveTrue();

    Optional<Product> findByIdAndActiveTrue(Long id);

    // Returns 1 if the stock was held, 0 if there wasn't enough (or the product is
    // inactive)
    @Modifying
    @Query("UPDATE Product p SET p.stock = p.stock - :qty " +
            "WHERE p.id = :id AND p.active = true AND p.stock >= :qty")
    int holdStock(@Param("id") Long id, @Param("qty") int qty);

    @Modifying
    @Query("UPDATE Product p SET p.stock = p.stock + :qty WHERE p.id = :id")
    int releaseStock(@Param("id") Long id, @Param("qty") int qty);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Product p SET p.pricePaise = :pricePaise WHERE p.id = :id")
    int updatePrice(
            @Param("id") Long id,
            @Param("pricePaise") Long pricePaise);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Product p SET p.stock = :stock WHERE p.id = :id")
    int updateStock(
            @Param("id") Long id,
            @Param("stock") Integer stock);
}