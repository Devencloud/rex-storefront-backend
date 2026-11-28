package com.dev.order_inventory_backend.controller;

import com.dev.order_inventory_backend.dto.AuthResponse;
import com.dev.order_inventory_backend.dto.LoginRequest;
import com.dev.order_inventory_backend.dto.MessageResponse;
import com.dev.order_inventory_backend.dto.RefreshRequest;
import com.dev.order_inventory_backend.dto.RegisterRequest;
import com.dev.order_inventory_backend.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse register(@Valid @RequestBody RegisterRequest request) {
        authService.register(request);
        return new MessageResponse("User registered successfully");
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request);
    }

    @PostMapping("/logout")
    public MessageResponse logout(@Valid @RequestBody RefreshRequest request) {
        authService.logout(request);
        return new MessageResponse("Logged out successfully");
    }
}