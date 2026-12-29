package com.product_service.dto;

import java.math.BigDecimal;

public record ProductVariantDto(Long variantId, Integer productId, Integer brandId,
        String sku, String processor, String ram, String storage,
        BigDecimal price, Integer availableQuantity, boolean active, String currency,
        String manufacturerReference, String color) {
    public ProductVariantDto(Long variantId, Integer productId, Integer brandId, String sku,
                             String processor, String ram, String storage, BigDecimal price,
                             Integer availableQuantity, boolean active, String currency) {
        this(variantId, productId, brandId, sku, processor, ram, storage, price, availableQuantity,
                active, currency, null, null);
    }
}
