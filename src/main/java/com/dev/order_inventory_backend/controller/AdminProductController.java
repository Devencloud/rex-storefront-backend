
package com.dev.order_inventory_backend.controller;

import com.dev.order_inventory_backend.dto.AdminProductResponse;
import com.dev.order_inventory_backend.dto.UpdateProductRequest;
import com.dev.order_inventory_backend.service.AdminProductService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/products")
public class AdminProductController {

    private final AdminProductService adminProductService;

    public AdminProductController(AdminProductService adminProductService) {
        this.adminProductService = adminProductService;
    }

    @GetMapping
    public List<AdminProductResponse> getAllProducts() {
        return adminProductService.getAllProducts();
    }

    @PatchMapping("/{id}")
    public AdminProductResponse updateProduct(
            @PathVariable Long id,
            @Valid @RequestBody UpdateProductRequest request) {

        return adminProductService.updateProduct(id, request);
    }
}
