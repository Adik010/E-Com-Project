package com.order_service.feign;


import com.order_service.dto.CartDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "cart-service", url = "http://localhost:8083")
public interface CartFeignClient {
    @GetMapping("/api/v1/cart/{uuid}")
    CartDto getCart(@PathVariable("uuid") String uuid);

    @DeleteMapping("/api/v1/cart/{uuid}/clear")
    void clearCart(@PathVariable("uuid") String uuid);
}
