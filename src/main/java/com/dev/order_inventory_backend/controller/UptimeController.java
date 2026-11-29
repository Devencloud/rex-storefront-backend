package com.dev.order_inventory_backend.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UptimeController {

    @GetMapping("/health")
    public String healthCheck() {
        return "REX Storefront Backend is alive!";
    }
}