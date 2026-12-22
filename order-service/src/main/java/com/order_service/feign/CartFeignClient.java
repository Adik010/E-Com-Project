package com.order_service.feign;


import com.order_service.dto.CartDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "cart-service")
public interface CartFeignClient {
    @GetMapping("/api/v1/cart/{uuid}/validate")
    CartDto getCart(@PathVariable("uuid") String uuid, @org.springframework.web.bind.annotation.RequestHeader("Authorization") String token);

    @DeleteMapping("/api/v1/cart/{uuid}/checkout/{version}")
    void clearCart(@PathVariable("version") long version, @PathVariable("uuid") String uuid, @org.springframework.web.bind.annotation.RequestHeader("Authorization") String token);
}
