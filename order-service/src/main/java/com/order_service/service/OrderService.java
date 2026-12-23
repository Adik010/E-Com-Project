package com.order_service.service;


import com.order_service.dto.CartDto;
import com.order_service.dto.CartItemDto;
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

    public Order placeOrder(String uuid, String token, String requestKey) {
        if (!requestKey.matches("[a-zA-Z0-9_-]{1,100}")) throw new ResponseStatusException(BAD_REQUEST);
        var customer = customers.me(token);
        if (!"ROLE_CUSTOMER".equals(customer.role()) || customer.email()==null || customer.email().isBlank())
            throw new ResponseStatusException(FORBIDDEN);
        var existing = orderRepository.findByUserIdAndRequestKey(customer.id(),requestKey);
        if (existing.isPresent()) {
            var previous = existing.get();
            if (!uuid.equals(previous.getCartUuid()) || List.of("STARTED","CANCELLED","CANCELLING").contains(previous.getOrderStatus()))
                throw new ResponseStatusException(CONFLICT);
            return previous;
        }
        CartDto cart = cartFeignClient.getCart(uuid,token);
        if (cart==null || !customer.id().equals(cart.getUserId()) || cart.getItems().isEmpty()
                || !"DZD".equals(cart.getCurrency())) throw new ResponseStatusException(CONFLICT);
        Order order = new Order();
        order.setCreatedAt(Instant.now());
        order.setRequestKey(requestKey);
        order.setSnapshot(cart.getUuid()+"/"+cart.getVersion());
        order.setCurrency(cart.getCurrency());
        order.setEmail(customer.email());
        order.setCartUuid(uuid);
        order.setUserId(cart.getUserId());
        order.setOrderStatus("STARTED");

        BigDecimal total = BigDecimal.ZERO;


        //3. Covert cart items to order items
        for (CartItemDto cartItem : cart.getItems()){
            OrderItem orderItem = new OrderItem();
            orderItem.setVariantId(cartItem.getVariantId());
            orderItem.setProductId(cartItem.getProductId());
            orderItem.setQuantity(cartItem.getQuantity());
            orderItem.setPrice(cartItem.getPrice());
            orderItem.setOrder(order);
            orderItem.setBrandId(cartItem.getBrandId());
            order.getItems().add(orderItem);
            total = total.add(orderItem.getPrice().multiply(BigDecimal.valueOf(cartItem.getQuantity())));
        }
        order.setTotalAmount(total);

        //4. Save Order
        // Commit the intent before making remote calls. Each repository write is a short transaction.
        Order saved = orderRepository.saveAndFlush(order);
        try {
            var lines = order.getItems().stream().map(i ->
                new StockClient.Line(i.getVariantId(),i.getQuantity(),i.getPrice())).toList();
            stock.change(key,saved.getId(),"reserve",lines);
            cartFeignClient.clearCart(cart.getVersion(),uuid,token);
        } catch (RuntimeException failure) {
            cancel(saved);
            throw failure;
        }
        saved.setOrderStatus("CREATED");
        return orderRepository.saveAndFlush(saved);
    }

    private void cancel(Order order) {
        order.setOrderStatus("CANCELLING");
        Order pending = orderRepository.saveAndFlush(order);
        stock.change(key,pending.getId(),"release",List.of());
        pending.setOrderStatus("CANCELLED");
        pending.setSnapshot(null);
        orderRepository.saveAndFlush(pending);
    }

    @org.springframework.scheduling.annotation.Scheduled(fixedDelay=60000)
    public void recover() {
        var stale = new java.util.ArrayList<>(orderRepository.findTop100ByOrderStatusInAndCreatedAtBefore(
                List.of("STARTED","CREATED","CANCELLING"), Instant.now().minusSeconds(900)));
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
