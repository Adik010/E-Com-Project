package com.order_service.controller;


import com.order_service.entity.Order;
import com.order_service.service.OrderService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/order")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/place")
    public ResponseEntity<?> placeOrder(
            @RequestHeader("X-CART-ID") String uuid, @RequestHeader("Authorization") String token) {

        Order order = orderService.placeOrder(uuid, token);

        return ResponseEntity.ok(Map.of(
                "message","Order placed successfully",
                "orderId", order.getId(),
                "totalAmount", order.getTotalAmount()
        ));
    }

    @PutMapping("/{orderId}")// Developed this so that it is called after the payment is successful from the payment service
    public boolean updateOrderStatus(@PathVariable("orderId") long id) {
        return orderService.markOrderStatus(id);


    }

}

