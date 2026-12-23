package com.order_service;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
@FeignClient(name="auth")
public interface CustomerClient {
    record Customer(Long id,String role,String email) {}
    @GetMapping("/api/v1/auth/me")
    Customer me(@RequestHeader("Authorization") String token);
}
