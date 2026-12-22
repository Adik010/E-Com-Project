package com.cart_service.feign;
import java.math.BigDecimal;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
@FeignClient(name="product-service")
public interface ProductClient {
    record Variant(Long variantId, Long productId, Long brandId, BigDecimal price,
                   Integer availableQuantity, boolean active, String currency) {}
    @GetMapping("/api/v1/product/internal/variants/{id}")
    Variant variant(@PathVariable("id") Long id, @RequestHeader("Authorization") String token);
}
