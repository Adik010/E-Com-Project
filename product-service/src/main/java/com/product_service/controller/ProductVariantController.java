package com.product_service.controller;

import com.product_service.dto.APIResponseDto;
import com.product_service.dto.CreateProductVariantRequest;
import com.product_service.dto.ProductVariantDto;
import com.product_service.service.ProductVariantService;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/product")
public class ProductVariantController {
    private final ProductVariantService service;

    public ProductVariantController(ProductVariantService service) {
        this.service = service;
    }

    @PostMapping("/{productId}/variants")
    public ResponseEntity<APIResponseDto<ProductVariantDto>> create(
            @PathVariable Integer productId, @RequestBody CreateProductVariantRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new APIResponseDto<>("Variant created", 201, service.create(productId, request)));
    }

    @GetMapping("/{productId}/variants")
    public ResponseEntity<APIResponseDto<List<ProductVariantDto>>> list(@PathVariable Integer productId) {
        return ResponseEntity.ok(new APIResponseDto<>("Variants retrieved", 200, service.listActive(productId)));
    }

    @org.springframework.web.bind.annotation.PostMapping("/internal/variants/batch")
    public List<ProductVariantDto> batch(@RequestBody List<Long> ids) {
        return service.batch(ids);
    }

    @GetMapping("/internal/variants/{variantId}")
    public ProductVariantDto validation(@PathVariable Long variantId) {
        return service.getVariant(variantId);
    }

    @GetMapping("/variants/{variantId}")
    public ResponseEntity<APIResponseDto<ProductVariantDto>> get(@PathVariable Long variantId) {
        return ResponseEntity.ok(new APIResponseDto<>("Variant retrieved", 200, service.getVariant(variantId)));
    }
}
