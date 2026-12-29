package com.order_service.controller;


import com.order_service.dto.CashCheckout;
import com.order_service.dto.OrderSummary;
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
            @RequestHeader("X-CART-ID") String uuid, @RequestHeader("Authorization") String token,
            @RequestHeader("Idempotency-Key") String key) {

        Order order = orderService.placeOrder(uuid, token, key);

        return ResponseEntity.ok(Map.of(
                "message","Order placed successfully",
                "orderId", order.getId(),
                "totalAmount", order.getTotalAmount()
        ));
    }

    @PostMapping("/api/v1/order/quote")
    public CashCheckout.Quote quote(@RequestHeader("X-CART-ID") String uuid,
                                    @RequestHeader("Authorization") String token,
                                    @RequestBody CashCheckout.Destination destination) {
        return orderService.quote(uuid, token, destination);
    }

    @PostMapping("/api/v1/order/cash")
    public OrderSummary cash(@RequestHeader("X-CART-ID") String uuid,
                             @RequestHeader("Authorization") String token,
                             @RequestHeader("Idempotency-Key") String key,
                             @RequestBody CashCheckout.Request request) {
        return OrderSummary.from(orderService.placeCashOrder(uuid, token, key, request));
    }

    @GetMapping("/api/v1/order/{id}")
    public OrderSummary status(@PathVariable Long id, @RequestHeader("Authorization") String token) {
        return OrderSummary.from(orderService.ownedOrder(id, token));
    }

    @PostMapping("/api/v1/order/{id}/cancel")
    public OrderSummary cancel(@PathVariable Long id, @RequestHeader("Authorization") String token) {
        return OrderSummary.from(orderService.cancelCash(id, token));
    }

    @PostMapping("/api/v1/order/{id}/confirm")
    public OrderSummary confirm(@PathVariable Long id, @RequestHeader("Authorization") String token) {
        return OrderSummary.from(orderService.confirmCash(id, token));
    }

    @PostMapping("/api/v1/order/{id}/collect")
    public OrderSummary collect(@PathVariable Long id, @RequestHeader("Authorization") String token) {
        return OrderSummary.from(orderService.collectCash(id, token));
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
