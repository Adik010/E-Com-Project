package com.order_service.controller;


import com.order_service.entity.Order;
import com.order_service.service.OrderService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController

public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/api/v1/order/place")
    public ResponseEntity<?> placeOrder(
            @RequestHeader("X-CART-ID") String uuid, @RequestHeader("Authorization") String token, @org.springframework.web.bind.annotation.RequestHeader("Idempotency-Key") String key) {

        Order order = orderService.placeOrder(uuid, token, key);

        return ResponseEntity.ok(Map.of(
                "message","Order placed successfully",
                "orderId", order.getId(),
                "totalAmount", order.getTotalAmount()
        ));
    }

    public record Quote(long amount,String currency,String email,String sessionId) {}
    @PutMapping("/internal/orders/{id}/{action}")
    public Quote payment(@PathVariable Long id,@PathVariable String action,
            @RequestHeader("X-Service-Key") String secret,
            @RequestHeader(value="Authorization",required=false) String token,
            @RequestHeader(value="X-Session",required=false) String session) {
        var o = orderService.payment(id,secret,token,action,session);
        return new Quote(o.getTotalAmount().movePointRight(2).longValueExact(),o.getCurrency(),o.getEmail(),o.getSessionId());
    }
}
