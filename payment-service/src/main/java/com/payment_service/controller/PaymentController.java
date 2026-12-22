package com.payment_service.controller;
import com.payment_service.service.PaymentService;
import com.stripe.exception.StripeException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payment")
@lombok.RequiredArgsConstructor
public class PaymentController {
    private final PaymentService service;

    @PostMapping("/checkout/{orderId}")
    public String checkout(@PathVariable Long orderId,@RequestHeader("Authorization") String token) throws StripeException {
        return service.checkout(orderId,token);
    }

    @GetMapping("/return")
    public String complete() { return "Check your order status for payment confirmation."; }

    @PostMapping("/webhook")
    public void webhook(@RequestBody String body,@RequestHeader("Stripe-Signature") String signature) throws StripeException {
        service.handle(body,signature);
    }
}
