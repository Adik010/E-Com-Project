package com.order_service.service;


import com.order_service.dto.CartDto;
import com.order_service.dto.CartItemDto;
import com.order_service.dto.CashCheckout;
import com.order_service.entity.Order;
import com.order_service.entity.OrderItem;
import com.order_service.feign.CartFeignClient;
import com.order_service.repository.OrderRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

import com.order_service.*;
import java.util.List;
import java.time.Instant;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@org.springframework.scheduling.annotation.EnableScheduling
@lombok.RequiredArgsConstructor
public class OrderService {
    private final OrderRepository orderRepository;
    private final CartFeignClient cartFeignClient;

    private final StockClient stock;
    private final CustomerClient customers;
    @org.springframework.beans.factory.annotation.Value("${INTERNAL_KEY}") String key;

    public CashCheckout.Quote quote(String uuid, String token, CashCheckout.Destination destination) {
        checkCartId(uuid);
        BigDecimal fee = destination.fee();
        CartDto cart = validatedCart(uuid, token, customer(token));
        BigDecimal subtotal = subtotal(cart);
        return new CashCheckout.Quote(destination.mode(), destination.wilaya(), cart.getVersion(),
                subtotal, fee, subtotal.add(fee), cart.getCurrency());
    }

    public Order placeOrder(String uuid, String token, String requestKey) {
        return place(uuid, token, requestKey, null);
    }

    public Order placeCashOrder(String uuid, String token, String requestKey, CashCheckout.Request request) {
        checkCartId(uuid);
        request.validate();
        return place(uuid, token, requestKey, request);
    }

    private void checkCartId(String uuid) {
        if (!uuid.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
            throw new ResponseStatusException(BAD_REQUEST, "Invalid cart ID");
        }
    }

    private CustomerClient.Customer customer(String token) {
        var customer = customers.me(token);
        if (customer == null || customer.id() == null || !"ROLE_CUSTOMER".equals(customer.role())
                || customer.email() == null || customer.email().isBlank()) {
            throw new ResponseStatusException(FORBIDDEN);
        }
        return customer;
    }

    private CartDto validatedCart(String uuid, String token, CustomerClient.Customer customer) {
        CartDto cart = cartFeignClient.getCart(uuid, token);
        if (cart == null || !uuid.equals(cart.getUuid()) || !customer.id().equals(cart.getUserId())
                || cart.getItems() == null || cart.getItems().isEmpty() || !"DZD".equals(cart.getCurrency())) {
            throw new ResponseStatusException(CONFLICT);
        }
        return cart;
    }

    private BigDecimal subtotal(CartDto cart) {
        BigDecimal subtotal = BigDecimal.ZERO;
        for (CartItemDto item : cart.getItems()) {
            if (item == null || item.getVariantId() == null || item.getQuantity() == null || item.getQuantity() <= 0
                    || item.getPrice() == null || item.getPrice().signum() <= 0 || item.getPrice().scale() > 2) {
                throw new ResponseStatusException(CONFLICT, "Invalid cart item");
            }
            subtotal = subtotal.add(item.getPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
        }
        return subtotal;
    }

    private Order place(String uuid, String token, String requestKey, CashCheckout.Request cash) {
        if (!requestKey.matches("[a-zA-Z0-9_-]{1,100}")) throw new ResponseStatusException(BAD_REQUEST);
        var customer = customer(token);
        var existing = orderRepository.findByUserIdAndRequestKey(customer.id(), requestKey);
        if (existing.isPresent()) {
            var previous = existing.get();
            boolean sameRequest = cash == null ? "CARD".equals(previous.getPaymentMethod()) : cash.matches(previous);
            if (!sameRequest || !uuid.equals(previous.getCartUuid())
                    || List.of("STARTED","CANCELLED","CANCELLING").contains(previous.getOrderStatus())) {
                throw new ResponseStatusException(CONFLICT);
            }
            return previous;
        }

        CartDto cart = validatedCart(uuid, token, customer);
        BigDecimal total = subtotal(cart);
        Order order = new Order();
        if (cash != null) {
            BigDecimal fee = cash.destination().fee();
            total = total.add(fee);
            // No client-supplied price or fee is used as the source of truth.
            if (cash.cartVersion() != cart.getVersion() || total.compareTo(cash.totalAmount()) != 0) {
                throw new ResponseStatusException(CONFLICT, "Cart or delivery quote changed");
            }
            order.setPaymentMethod("CASH");
            order.setDeliveryMode(cash.mode());
            order.setWilaya(cash.wilaya());
            order.setDeliveryAddress(cash.address().strip());
            order.setDeliveryPhone(cash.phone());
            order.setDeliveryFee(fee);
        }
        order.setTotalAmount(total);
        order.setCreatedAt(Instant.now());
        order.setRequestKey(requestKey);
        order.setSnapshot(cart.getUuid() + "/" + cart.getVersion());
        order.setCurrency(cart.getCurrency());
        order.setEmail(customer.email());
        order.setCartUuid(uuid);
        order.setUserId(cart.getUserId());
        order.setOrderStatus("STARTED");

        for (CartItemDto item : cart.getItems()) {
            OrderItem line = new OrderItem();
            line.setVariantId(item.getVariantId());
            line.setProductId(item.getProductId());
            line.setQuantity(item.getQuantity());
            line.setPrice(item.getPrice());
            line.setOrder(order);
            line.setBrandId(item.getBrandId());
            order.getItems().add(line);
        }

        // Commit the intent before making remote calls. Each repository write is a short transaction.
        Order saved = orderRepository.saveAndFlush(order);
        try {
            var lines = order.getItems().stream().map(i ->
                    new StockClient.Line(i.getVariantId(), i.getQuantity(), i.getPrice())).toList();
            stock.change(key, saved.getId(), "reserve", lines);
            cartFeignClient.clearCart(cart.getVersion(), uuid, token);
        } catch (RuntimeException failure) {
            cancel(saved);
            throw failure;
        }
        saved.setOrderStatus(cash == null ? "CREATED" : "PENDING_CONFIRMATION");
        return orderRepository.saveAndFlush(saved);
    }

    public Order ownedOrder(Long id, String token) {
        Long userId = customer(token).id();
        return orderRepository.findById(id).filter(order -> userId.equals(order.getUserId()))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    public Order cancelCash(Long id, String token) {
        var order = ownedOrder(id, token);
        if (!"CASH".equals(order.getPaymentMethod())) throw new ResponseStatusException(CONFLICT);
        if ("CANCELLED".equals(order.getOrderStatus())) return order;
        if (!"PENDING_CONFIRMATION".equals(order.getOrderStatus())) throw new ResponseStatusException(CONFLICT);
        return cancel(order);
    }

    private Order staffCashOrder(Long id, String token) {
        var staff = customers.me(token);
        if (staff == null || staff.id() == null || !"ROLE_STORE".equals(staff.role())) {
            throw new ResponseStatusException(FORBIDDEN);
        }
        var order = orderRepository.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        if (!"CASH".equals(order.getPaymentMethod())) throw new ResponseStatusException(CONFLICT);
        return order;
    }

    public Order confirmCash(Long id, String token) {
        var order = staffCashOrder(id, token);
        if ("CONFIRMED".equals(order.getOrderStatus())) return order;
        if (!"PENDING_CONFIRMATION".equals(order.getOrderStatus())) throw new ResponseStatusException(CONFLICT);
        // Optimistic versioning serializes an operator's confirmation against a buyer's cancellation.
        order.setOrderStatus("CONFIRMED");
        return orderRepository.saveAndFlush(order);
    }

    public Order collectCash(Long id, String token) {
        var order = staffCashOrder(id, token);
        if ("COLLECTED".equals(order.getOrderStatus())) return order;
        if (!"CONFIRMED".equals(order.getOrderStatus())) throw new ResponseStatusException(CONFLICT);
        // The stock operation is idempotent by order ID if its response is lost.
        stock.change(key, id, "confirm", List.of());
        order.setOrderStatus("COLLECTED");
        return orderRepository.saveAndFlush(order);
    }

    private Order cancel(Order order) {
        order.setOrderStatus("CANCELLING");
        Order pending = orderRepository.saveAndFlush(order);
        stock.change(key, pending.getId(), "release", List.of());
        pending.setOrderStatus("CANCELLED");
        pending.setSnapshot(null);
        return orderRepository.saveAndFlush(pending);
    }

    @org.springframework.scheduling.annotation.Scheduled(fixedDelay=60000)
    public void recover() {
        var stale = new java.util.ArrayList<>(orderRepository.findTop100ByOrderStatusInAndCreatedAtBefore(
                List.of("STARTED","CREATED","CANCELLING"), Instant.now().minusSeconds(900)));
        // Demo policy: unconfirmed cash orders cannot hold inventory indefinitely.
        stale.addAll(orderRepository.findTop100ByOrderStatusInAndCreatedAtBefore(
                List.of("PENDING_CONFIRMATION"), Instant.now().minusSeconds(24 * 3600)));
        // Payment can only return a hosted URL after binding the session.
        stale.addAll(orderRepository.findTop100ByOrderStatusAndSessionIdIsNullAndCreatedAtBefore(
                "PAYING",Instant.now().minusSeconds(3600)));
        for (var order : stale) {
            try { cancel(order); }
            catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(getClass()).warn("Release pending for order {}",order.getId());
            }
        }
    }

    public Order payment(Long id,String secret,String token,String action,String session) {
        if (key.isBlank() || !key.equals(secret)) throw new ResponseStatusException(FORBIDDEN);
        var order = orderRepository.findById(id).orElseThrow(()->new ResponseStatusException(NOT_FOUND));
        if (!"CARD".equals(order.getPaymentMethod())) throw new ResponseStatusException(CONFLICT);
        String state = order.getOrderStatus();
        if ("start".equals(action)) {
            if (token==null || !order.getUserId().equals(customers.me(token).id()))
                throw new ResponseStatusException(FORBIDDEN);
            if ("PAYING".equals(state)) return order;
            if (!"CREATED".equals(state)) throw new ResponseStatusException(CONFLICT);
            order.setOrderStatus("PAYING");
            return orderRepository.saveAndFlush(order);
        }

        if (session==null || session.isBlank() || session.length()>255)
            throw new ResponseStatusException(CONFLICT);
        if ("bind".equals(action) && "PAYING".equals(state) && order.getSessionId()==null) {
            order.setSessionId(session);
            return orderRepository.saveAndFlush(order);
        }

        // Only checkout may bind a session. Webhook retries must match the original binding.
        if (!session.equals(order.getSessionId())) throw new ResponseStatusException(CONFLICT);
        if ("verify".equals(action) && List.of("PAYING","PAID","CANCELLED").contains(state)) return order;
        if ("bind".equals(action) && "PAYING".equals(state)) return order;
        if ("paid".equals(action) && "PAID".equals(state)) return order;
        if ("expired".equals(action) && "CANCELLED".equals(state)) return order;
        if (!"PAYING".equals(state)) throw new ResponseStatusException(CONFLICT);
        if ("expired".equals(action)) {
            cancel(order);
            return order;
        }
        if (!"paid".equals(action)) throw new ResponseStatusException(BAD_REQUEST);
        stock.change(key,id,"confirm",List.of());
        order.setOrderStatus("PAID");
        return orderRepository.saveAndFlush(order);
    }
}
