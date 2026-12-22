package com.product_service.dto;
import java.util.List;
public record ProductDetailsDto(Integer id, String name, Integer categoryId, Integer subCategoryId,
    List<BrandDetails> brands, List<ProductVariantDto> variants) {
    public record BrandDetails(Integer id, String name, List<String> images) {}
}
