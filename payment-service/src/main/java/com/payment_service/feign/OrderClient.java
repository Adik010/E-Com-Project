package com.payment_service.feign;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

@FeignClient(name="order-service")
public interface OrderClient {
    record Quote(long amount,String currency,String email,String sessionId) {}
    @PutMapping("/internal/orders/{id}/{action}")
    Quote payment(@PathVariable("id") Long id,@PathVariable("action") String action,
                  @RequestHeader("X-Service-Key") String secret,
                  @RequestHeader(value="Authorization",required=false) String token,
                  @RequestHeader(value="X-Session",required=false) String session);
}
