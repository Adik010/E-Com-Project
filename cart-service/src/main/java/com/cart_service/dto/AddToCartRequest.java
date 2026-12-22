package com.cart_service.dto;

import lombok.*;

import java.math.BigDecimal;


@Data
@NoArgsConstructor
@AllArgsConstructor
public class AddToCartRequest {
    private Long variantId;
    private Long productId;
    private Long brandId;
    private Integer quantity;
    private BigDecimal price;
}
