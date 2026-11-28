
package com.dev.order_inventory_backend.service;

import com.dev.order_inventory_backend.dto.AddCartItemRequest;
import com.dev.order_inventory_backend.dto.CartItemResponse;
import com.dev.order_inventory_backend.dto.CartResponse;
import com.dev.order_inventory_backend.dto.UpdateCartItemRequest;
import com.dev.order_inventory_backend.entity.CartItem;
import com.dev.order_inventory_backend.entity.Product;
import com.dev.order_inventory_backend.repository.CartItemRepository;
import com.dev.order_inventory_backend.repository.ProductRepository;
import com.dev.order_inventory_backend.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class CartService {

    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    public CartService(CartItemRepository cartItemRepository,
            ProductRepository productRepository,
            UserRepository userRepository) {
        this.cartItemRepository = cartItemRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public CartResponse getCart(Long userId) {
        List<CartItemResponse> items = cartItemRepository.findByUserId(userId).stream()
                .map(ci -> {
                    Product p = ci.getProduct();
                    long lineTotal = p.getPricePaise() * ci.getQuantity();
                    return new CartItemResponse(p.getId(), p.getName(), p.getImageUrl(),
                            p.getPricePaise(), ci.getQuantity(), lineTotal,
                            p.isActive() && p.getStock() > 0);
                })
                .toList();

        long total = items.stream()
                .mapToLong(CartItemResponse::getLineTotalPaise)
                .sum();

        return new CartResponse(items, total);
    }

    @Transactional
    public void addItem(Long userId, AddCartItemRequest request) {
        Product product = productRepository.findByIdAndActiveTrue(request.getProductId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Product not found"));

        CartItem item = cartItemRepository
                .findByUserIdAndProductId(userId, product.getId())
                .orElse(null);

        int currentQuantity = item == null ? 0 : item.getQuantity();
        long newQuantity = (long) currentQuantity + request.getQuantity();

        validateStock(product, newQuantity);

        if (item == null) {
            item = new CartItem();
            item.setUser(userRepository.getReferenceById(userId));
            item.setProduct(product);
        }

        item.setQuantity((int) newQuantity);
        cartItemRepository.save(item);
    }

    @Transactional
    public void updateQuantity(Long userId, Long productId,
            UpdateCartItemRequest request) {
        CartItem item = findItem(userId, productId);

        int currentQuantity = item.getQuantity();
        int requestedQuantity = request.getQuantity();

        if (requestedQuantity == 0) {
            cartItemRepository.delete(item);
            return;
        }

        // Validate stock only when the customer increases quantity.
        if (requestedQuantity > currentQuantity) {
            validateStock(item.getProduct(), requestedQuantity);
        }

        item.setQuantity(requestedQuantity);
        cartItemRepository.save(item);
    }

    @Transactional
    public void removeItem(Long userId, Long productId) {
        cartItemRepository.delete(findItem(userId, productId));
    }

    private void validateStock(Product product, long requestedQuantity) {
        if (!product.isActive()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "This product is no longer available");
        }

        if (product.getStock() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "This product is currently out of stock");
        }

        if (requestedQuantity > product.getStock()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only " + product.getStock() + " unit(s) are currently available");
        }
    }

    private CartItem findItem(Long userId, Long productId) {
        return cartItemRepository.findByUserIdAndProductId(userId, productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Item not in cart"));
    }
}
