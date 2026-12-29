package com.order_service.dto;

import com.order_service.entity.Order;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

/** The two supported destinations and rates are a local demo, not a carrier tariff. */
public final class CashCheckout {
    private CashCheckout() {}

    public record Destination(String mode, String wilaya) {
        public BigDecimal fee() {
            if (!("HOME".equals(mode) || "PICKUP".equals(mode))
                    || !("Setif".equals(wilaya) || "Alger".equals(wilaya))) {
                throw new ResponseStatusException(BAD_REQUEST, "Unsupported delivery option");
            }
            return "HOME".equals(mode) && "Alger".equals(wilaya)
                    ? new BigDecimal("600.00") : BigDecimal.ZERO;
        }
    }

    public record Request(String mode, String wilaya, String address, String phone,
                          Long cartVersion, BigDecimal totalAmount) {
        public Destination destination() {
            return new Destination(mode, wilaya);
        }

        public void validate() {
            destination().fee();
            if (address == null || address.strip().length() < 3 || address.length() > 200
                    || address.codePoints().anyMatch(Character::isISOControl)
                    || phone == null || !phone.matches("(?:0|[+]213)[567][0-9]{8}")
                    || cartVersion == null || cartVersion < 0
                    || totalAmount == null || totalAmount.signum() <= 0 || totalAmount.scale() > 2) {
                throw new ResponseStatusException(BAD_REQUEST, "Invalid address, phone or quote");
            }
        }

        public boolean matches(Order order) {
            return "CASH".equals(order.getPaymentMethod())
                    && (order.getCartUuid() + "/" + cartVersion).equals(order.getSnapshot())
                    && mode.equals(order.getDeliveryMode()) && wilaya.equals(order.getWilaya())
                    && address.strip().equals(order.getDeliveryAddress()) && phone.equals(order.getDeliveryPhone())
                    && totalAmount.compareTo(order.getTotalAmount()) == 0;
        }
    }

    public record Quote(String mode, String wilaya, long cartVersion, BigDecimal subtotal,
                        BigDecimal deliveryFee, BigDecimal totalAmount, String currency) {}
}
