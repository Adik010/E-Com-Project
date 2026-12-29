package com.product_service.dto;

import java.math.BigDecimal;

public record CreateProductVariantRequest(Integer brandId, String sku,
        String processor, String ram, String storage, BigDecimal price,
        Integer quantity, String manufacturerReference, String color) {
    public CreateProductVariantRequest(Integer brandId, String sku, String processor, String ram,
                                       String storage, BigDecimal price, Integer quantity) {
        this(brandId, sku, processor, ram, storage, price, quantity, null, null);
    }
}
