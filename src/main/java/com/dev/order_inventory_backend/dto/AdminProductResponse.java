
package com.dev.order_inventory_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class AdminProductResponse {

    private Long id;
    private String name;
    private String description;
    private Long pricePaise;
    private Integer stock;
    private String imageUrl;
    private boolean active;
}
