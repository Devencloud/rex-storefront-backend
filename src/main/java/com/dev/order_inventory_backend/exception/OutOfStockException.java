package com.dev.order_inventory_backend.exception;

import lombok.Getter;

import java.util.List;

// Must stay unchecked (RuntimeException), so @Transactional rolls back when it is thrown
@Getter
public class OutOfStockException extends RuntimeException {

    private final List<StockIssue> issues;

    public OutOfStockException(List<StockIssue> issues) {
        super("Some items are unavailable");
        this.issues = issues;
    }
}