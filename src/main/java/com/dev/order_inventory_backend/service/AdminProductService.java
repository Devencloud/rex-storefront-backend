
package com.dev.order_inventory_backend.service;

import com.dev.order_inventory_backend.dto.AdminProductResponse;
import com.dev.order_inventory_backend.dto.UpdateProductRequest;
import com.dev.order_inventory_backend.entity.Product;
import com.dev.order_inventory_backend.repository.ProductRepository;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class AdminProductService {

    private final ProductRepository productRepository;

    public AdminProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Transactional(readOnly = true)
    public List<AdminProductResponse> getAllProducts() {
        return productRepository.findAll(Sort.by(Sort.Direction.ASC, "id"))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AdminProductResponse updateProduct(
            Long productId,
            UpdateProductRequest request) {

        // Exactly one field must be provided.
        if ((request.getPricePaise() == null && request.getStock() == null)
                || (request.getPricePaise() != null && request.getStock() != null)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Provide exactly one field: pricePaise or stock"
            );
        }

        // Check whether the product exists.
        productRepository.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Product not found"
                ));

        // Update only the requested field.
        if (request.getPricePaise() != null) {
            productRepository.updatePrice(
                    productId,
                    request.getPricePaise()
            );
        } else {
            productRepository.updateStock(
                    productId,
                    request.getStock()
            );
        }

        // Fetch the updated product after the bulk update.
        // clearAutomatically = true clears the previous cached entity.
        Product updatedProduct = productRepository.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Product not found"
                ));

        return toResponse(updatedProduct);
    }

    private AdminProductResponse toResponse(Product product) {
        return new AdminProductResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getPricePaise(),
                product.getStock(),
                product.getImageUrl(),
                product.isActive()
        );
    }
}
