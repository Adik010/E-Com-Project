package com.product_service.service;

import com.product_service.dto.CreateProductVariantRequest;
import com.product_service.dto.ProductVariantDto;
import com.product_service.entity.Brand;
import com.product_service.entity.ProductVariant;
import com.product_service.repository.BrandRepository;
import com.product_service.repository.ProductVariantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.List;

@Service
public class ProductVariantService {
    private final ProductVariantRepository variants;
    private final BrandRepository brands;

    public ProductVariantService(ProductVariantRepository variants, BrandRepository brands) {
        this.variants = variants;
        this.brands = brands;
    }

    @Transactional
    public ProductVariantDto create(Integer productId, CreateProductVariantRequest request) {
        if (productId == null || request == null || request.brandId() == null
                || request.sku() == null || request.sku().isBlank()
                || request.price() == null || request.price().signum() <= 0
                || request.price().stripTrailingZeros().scale() > 2
                || request.price().compareTo(new BigDecimal("9999999999.99")) > 0
                || request.quantity() == null || request.quantity() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid variant data");
        }
        String sku = request.sku().strip().toUpperCase(Locale.ROOT);
        if (sku.length() > 100 || tooLong(request.processor(), 100)
                || tooLong(request.ram(), 50) || tooLong(request.storage(), 100)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Variant field exceeds maximum length");
        }
        ProductVariant variant = new ProductVariant();
        applyAttributes(variant, request.manufacturerReference(), request.color());
        Brand brand = brands.findById(request.brandId()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Brand not found"));
        if (brand.getProducts() == null || !productId.equals(brand.getProducts().getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Brand does not belong to product");
        }
        if (variants.existsBySku(sku)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "SKU already exists");
        }
        variant.setBrand(brand);
        variant.setSku(sku);
        variant.setProcessor(request.processor());
        variant.setRam(request.ram());
        variant.setStorage(request.storage());
        variant.setPrice(request.price());
        variant.setQuantity(request.quantity());
        return toDto(variants.saveAndFlush(variant));
    }

    @Transactional(readOnly = true)
    public ProductVariantDto getVariant(Long id) {
        return toDto(variants.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Variant not found")));
    }

    @Transactional(readOnly = true)
    public List<ProductVariantDto> listActive(Integer productId) {
        return variants.findActiveByProductId(productId).stream().map(this::toDto).toList();
    }

    private boolean tooLong(String value, int limit) {
        return value != null && value.length() > limit;
    }

    // Omitted or null fields leave PATCH data unchanged. An empty string clears a field.
    public static void applyAttributes(ProductVariant variant, String manufacturerReference, String color) {
        if (manufacturerReference != null)
            variant.setManufacturerReference(attribute(manufacturerReference, "manufacturerReference", 100));
        if (color != null)
            variant.setColor(attribute(color, "color", 50));
    }

    private static String attribute(String input, String field, int limit) {
        String value = input.strip();
        if (value.length() > limit || value.chars().anyMatch(Character::isISOControl))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid " + field);
        return value.isEmpty() ? null : value;
    }

    @Transactional(readOnly=true)
    public List<ProductVariantDto> batch(List<Long> ids) {
        if (ids.isEmpty() || ids.size()>200 || ids.stream().anyMatch(java.util.Objects::isNull))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return variants.batch(ids).stream().map(this::toDto).toList();
    }

    private ProductVariantDto toDto(ProductVariant v) {
        return new ProductVariantDto(v.getId(), v.getBrand().getProducts().getId(),
                v.getBrand().getId(), v.getSku(), v.getProcessor(), v.getRam(),
                v.getStorage(), v.getPrice(), v.getQuantity(), v.isActive(), "DZD",
                v.getManufacturerReference(), v.getColor());
    }
}
