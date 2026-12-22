package com.cart_service.feign;
import java.math.BigDecimal;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
@FeignClient(name="product-service")
public interface ProductClient {
    record Variant(Long variantId, Long productId, Long brandId, BigDecimal price,
                   Integer availableQuantity, boolean active, String currency) {}
    @org.springframework.web.bind.annotation.PostMapping("/api/v1/product/internal/variants/batch")
    java.util.List<Variant> batch(@org.springframework.web.bind.annotation.RequestBody java.util.List<Long> ids,
                                  @RequestHeader("Authorization") String token);

    record PublicVariant(Variant data) {}
    @GetMapping("/api/v1/product/variants/{id}")
    PublicVariant publicVariant(@PathVariable("id") Long id);
    @GetMapping("/api/v1/product/internal/variants/{id}")
    Variant variant(@PathVariable("id") Long id, @RequestHeader("Authorization") String token);
}
