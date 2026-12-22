package com.cart_service.feign;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
@FeignClient(name="auth", contextId="cartIdentity")
public interface IdentityClient {
    record Identity(Long id, String role) {}
    @GetMapping("/api/v1/auth/me")
    Identity me(@RequestHeader("Authorization") String token);
}
