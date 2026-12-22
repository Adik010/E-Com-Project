package com.product_service.controller;

import com.product_service.dto.APIResponseDto;
import com.product_service.dto.ProductVariantDto;
import com.product_service.repository.ProductsRepository;
import com.product_service.service.ProductVariantService;
import com.product_service.entity.Image;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.List;

@RestController
@RequestMapping("/api/v1/product")
public class ProductDetailsController {
    private final ProductsRepository products;
    private final ProductVariantService variants;

    public ProductDetailsController(ProductsRepository products, ProductVariantService variants) {
        this.products = products;
        this.variants = variants;
    }

    public record BrandDetails(Integer id, String name, List<String> images) {}
    public record Details(Integer id, String name, Integer subCategoryId,
                          List<BrandDetails> brands, List<ProductVariantDto> variants) {}

    @GetMapping("/{productId}")
    @Transactional(readOnly = true)
    public APIResponseDto<Details> details(@PathVariable Integer productId) {
        var product = products.findById(productId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        var brands = product.getBrands().stream()
                .map(b -> new BrandDetails(b.getId(), b.getName(),
                        b.getImages().stream().map(Image::getUrl).toList())).toList();
        return new APIResponseDto<>("Product retrieved", 200,
                new Details(product.getId(), product.getName(),
                        product.getSubCategory() == null ? null : product.getSubCategory().getId(),
                        brands, variants.listActive(productId)));
    }
}
