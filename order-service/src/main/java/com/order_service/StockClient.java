package com.order_service;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
@FeignClient(name="product-service")
public interface StockClient {
    record Line(Long variantId,int quantity,java.math.BigDecimal price) {}
    @PutMapping("/internal/stock/{id}/{action}")
    void change(@RequestHeader("X-Service-Key") String key, @PathVariable("id") Long id,
                @PathVariable("action") String action, @RequestBody java.util.List<Line> lines);
}
