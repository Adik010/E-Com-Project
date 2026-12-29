package com.product_service.controller;

import com.product_service.dto.APIResponseDto;
import com.product_service.entity.*;
import com.product_service.repository.*;
import com.product_service.service.ProductVariantService;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1/product/admin")
public class CatalogueAdminController {
    @jakarta.persistence.PersistenceContext jakarta.persistence.EntityManager em;
    private final ProductsRepository products;
    private final SubCategoryRepository subcategories;
    private final BrandRepository brands;
    private final ProductVariantRepository variants;
    public CatalogueAdminController(ProductsRepository products, SubCategoryRepository subcategories,
                                    BrandRepository brands, ProductVariantRepository variants) {
        this.products = products; this.subcategories = subcategories; this.brands = brands; this.variants = variants;
    }
    public record ProductRequest(String name, Integer subCategoryId) {}
    public record BrandRequest(String name, BigDecimal price) {}
    public record InventoryRequest(Integer quantity, BigDecimal price, Boolean active,
                                   String manufacturerReference, String color) {
        public InventoryRequest(Integer quantity, BigDecimal price, Boolean active) {
            this(quantity, price, active, null, null);
        }
    }
    public record ProductResult(Integer id, String name, Integer subCategoryId) {}
    public record InventoryResult(Long id, Integer quantity, BigDecimal price, boolean active,
                                  String manufacturerReference, String color) {
        public InventoryResult(Long id, Integer quantity, BigDecimal price, boolean active) {
            this(id, quantity, price, active, null, null);
        }
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public APIResponseDto<ProductResult> create(@RequestBody ProductRequest request) {
        return saveProduct(new Products(), request, 201);
    }

    @PutMapping("/products/{id}")
    @Transactional
    public APIResponseDto<ProductResult> update(@PathVariable Integer id, @RequestBody ProductRequest request) {
        return saveProduct(products.findById(id).orElseThrow(() -> missing("Product")), request, 200);
    }

    private APIResponseDto<ProductResult> saveProduct(Products p, ProductRequest r, int status) {
        String name = name(r.name());
        if (r.subCategoryId() == null) throw invalid();
        p.setSubCategory(subcategories.findById(r.subCategoryId()).orElseThrow(() -> missing("Subcategory")));
        p.setName(name);
        p = products.save(p);
        return new APIResponseDto<>("Product saved", status, new ProductResult(p.getId(), p.getName(), p.getSubCategory().getId()));
    }

    @PostMapping("/products/{id}/brands")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public APIResponseDto<Integer> addBrand(@PathVariable Integer id, @RequestBody BrandRequest r) {
        var p = products.findById(id).orElseThrow(() -> missing("Product"));
        var b = new Brand();
        b.setName(name(r.name())); b.setPrice(price(r.price())); b.setProducts(p);
        return new APIResponseDto<>("Brand created", 201, brands.save(b).getId());
    }

    @PatchMapping("/variants/{id}")
    @Transactional
    public APIResponseDto<InventoryResult> inventory(@PathVariable Long id, @RequestBody InventoryRequest r) {
        if (r.quantity() == null && r.price() == null && r.active() == null
                && r.manufacturerReference() == null && r.color() == null) throw invalid();
        var v = variants.findById(id).orElseThrow(() -> missing("Variant"));
        ProductVariantService.applyAttributes(v, r.manufacturerReference(), r.color());
        if (r.quantity() != null) {
            if (r.quantity() < 0) throw invalid();
            v.setQuantity(r.quantity());
        }
        if (r.price() != null) {
            var amount = price(r.price());
            if (em!=null) com.product_service.Inventory.recordPrice(em,v,amount);
            v.setPrice(amount);
        }
        if (r.active() != null) v.setActive(r.active());
        variants.saveAndFlush(v);
        return new APIResponseDto<>("Inventory updated", 200,
                new InventoryResult(v.getId(), v.getQuantity(), v.getPrice(), v.isActive(),
                        v.getManufacturerReference(), v.getColor()));
    }

    private String name(String value) {
        if (value == null || value.isBlank() || value.strip().length() > 255) throw invalid();
        return value.strip();
    }
    private BigDecimal price(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.stripTrailingZeros().scale() > 2
                || value.compareTo(new BigDecimal("9999999999.99")) > 0) throw invalid();
        return value;
    }
    private ResponseStatusException invalid() { return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid catalogue data"); }
    private ResponseStatusException missing(String type) { return new ResponseStatusException(HttpStatus.NOT_FOUND, type + " not found"); }
}
