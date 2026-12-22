package com.product_service.dto;

import java.math.BigDecimal;

public record CreateProductVariantRequest(Integer brandId, String sku,
        String processor, String ram, String storage, BigDecimal price,
        Integer quantity) {}
