package com.order_service.dto;


import lombok.*;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor

public class CartItemDto {
    private Long variantId;
    private Long productId;
    private Long brandId;
    private Integer quantity;
    private BigDecimal price;

}
