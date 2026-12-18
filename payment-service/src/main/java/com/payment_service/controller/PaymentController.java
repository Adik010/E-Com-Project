package com.payment_service.controller;


import com.payment_service.dto.OrderEvent;
import com.payment_service.kafka.OrderProducer;
import com.payment_service.service.PaymentService;
import com.stripe.model.checkout.Session;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/v1/payment")
public class PaymentController {
    private final PaymentService paymentService;
    private final OrderProducer producer;

    public PaymentController(PaymentService paymentService, OrderProducer producer) {
        this.paymentService = paymentService;
        this.producer = producer;
    }

    @PostMapping("/checkout/{orderId}")
    public String createPaymentSession(@PathVariable Long orderId){
        Session PaymentUrl=paymentService.createCheckoutSession(orderId,10000L);

        return PaymentUrl.getUrl();
    }

    @GetMapping("/success")
    public String paymentSuccess(@RequestParam Long orderId){
        boolean status = paymentService.markOrderAsPaid(orderId);
        OrderEvent event=new OrderEvent();
        event.setOrderId(orderId);
        event.setEmail("");
        event.setMobile("");
        producer.sendOrderEvent(event);
        return "Payment success for orderId "+orderId;
    }

}
