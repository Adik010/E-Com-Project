package com.product_service.dto;

import java.math.BigDecimal;

public record ProductVariantDto(Long variantId, Integer productId, Integer brandId,
        String sku, String processor, String ram, String storage,
        BigDecimal price, Integer availableQuantity, boolean active, String currency) {}
