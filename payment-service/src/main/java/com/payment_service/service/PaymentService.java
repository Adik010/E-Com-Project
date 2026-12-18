package com.payment_service.service;


import com.payment_service.feign.OrderClient;
import com.stripe.model.checkout.Session;
import com.stripe.param.checkout.SessionCreateParams;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;



@Service
public class PaymentService {
    private final OrderClient orderClient;

    public PaymentService(OrderClient orderClient) {
        this.orderClient = orderClient;
    }

    public Session createCheckoutSession(Long orderId, Long amount){
        SessionCreateParams params=SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setSuccessUrl("http://localhost:8085/api/v1/payment/success?orderId="+orderId)
                .setCancelUrl("http://localhost:8085/cancel")
                .addLineItem(
                        SessionCreateParams.LineItem.builder()
                                .setQuantity(1L)
                                .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                                        .setCurrency("USD")
                                        .setUnitAmount(amount)
                                        .setProductData(
                                                SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                                        .setName("Order Payment")
                                                        .build()
                                        )
                                        .build()
                                )
                                .build()
                )
                .build();
        try {
            return Session.create(params);
        } catch (Exception e) {
            throw new RuntimeException("Error creating Stripe Session",e);
        }
    }

    public boolean markOrderAsPaid(Long orderId) {
        //Code to update order status
        Boolean stringResponseEntity = orderClient.updateOrderStatus(orderId);

        return false;
    }
}
