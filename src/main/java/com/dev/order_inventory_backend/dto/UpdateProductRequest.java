
package com.dev.order_inventory_backend.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateProductRequest {

    @Positive(message = "Price must be greater than zero")
    private Long pricePaise;

    @PositiveOrZero(message = "Stock cannot be negative")
    private Integer stock;
}
