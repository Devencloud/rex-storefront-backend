package com.dev.order_inventory_backend.controller;

import com.dev.order_inventory_backend.dto.AddCartItemRequest;
import com.dev.order_inventory_backend.dto.CartResponse;
import com.dev.order_inventory_backend.dto.MessageResponse;
import com.dev.order_inventory_backend.dto.UpdateCartItemRequest;
import com.dev.order_inventory_backend.service.CartService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public CartResponse getCart(@AuthenticationPrincipal Long userId) {
        return cartService.getCart(userId);
    }

    @PostMapping("/items")
    public MessageResponse addItem(@AuthenticationPrincipal Long userId,
                                   @Valid @RequestBody AddCartItemRequest request) {
        cartService.addItem(userId, request);
        return new MessageResponse("Product added to cart successfully");
    }

    @PatchMapping("/items/{productId}")
    public MessageResponse updateQuantity(@AuthenticationPrincipal Long userId,
                                          @PathVariable Long productId,
                                          @Valid @RequestBody UpdateCartItemRequest request) {
        cartService.updateQuantity(userId, productId, request);
        return new MessageResponse("Cart quantity updated successfully");
    }

    @DeleteMapping("/items/{productId}")
    public MessageResponse removeItem(@AuthenticationPrincipal Long userId,
                                      @PathVariable Long productId) {
        cartService.removeItem(userId, productId);
        return new MessageResponse("Product removed from cart successfully");
    }
}