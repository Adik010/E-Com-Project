package com.order_service.dto;

import com.order_service.entity.Order;

import java.math.BigDecimal;

/** Keep contact details, request keys, cart IDs and provider IDs out of public responses. */
public record OrderSummary(Long orderId, String status, String paymentMethod, String mode, String wilaya,
                           BigDecimal subtotal, BigDecimal deliveryFee, BigDecimal totalAmount, String currency) {
    public static OrderSummary from(Order order) {
        BigDecimal fee = order.getDeliveryFee() == null ? BigDecimal.ZERO : order.getDeliveryFee();
        return new OrderSummary(order.getId(), order.getOrderStatus(), order.getPaymentMethod(),
                order.getDeliveryMode(), order.getWilaya(), order.getTotalAmount().subtract(fee), fee,
                order.getTotalAmount(), order.getCurrency());
    }
}
