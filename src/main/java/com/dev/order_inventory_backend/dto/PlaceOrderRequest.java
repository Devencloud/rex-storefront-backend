package com.dev.order_inventory_backend.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class PlaceOrderRequest {

    @NotEmpty
    private List<@NotNull Long> selectedProductIds;
}