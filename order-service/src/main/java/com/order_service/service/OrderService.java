package com.order_service.service;


import com.order_service.dto.CartDto;
import com.order_service.dto.CartItemDto;
import com.order_service.entity.Order;
import com.order_service.entity.OrderItem;
import com.order_service.feign.CartFeignClient;
import com.order_service.repository.OrderRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class OrderService {
    private final OrderRepository orderRepository;
    private final CartFeignClient cartFeignClient;

    public OrderService(OrderRepository orderRepository, CartFeignClient cartFeignClient) {
        this.orderRepository = orderRepository;
        this.cartFeignClient = cartFeignClient;
    }

    public Order placeOrder(String uuid, String token){
        CartDto cart = cartFeignClient.getCart(uuid, token);


        //1. Fetch cart from cart service
        if(cart == null || cart.getItems().isEmpty()){
            throw new RuntimeException("Empty Cart");
        }

        //2. Create Order
        Order order = new Order();
        order.setCartUuid(uuid);
        order.setUserId(cart.getUserId());
        order.setOrderStatus("CREATED");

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
        Order savedOrder = orderRepository.save(order);

        //5. Clear cart via API
        cartFeignClient.clearCart(uuid, token);

        return savedOrder;
    }

    public boolean markOrderStatus(long id) {
        Order order = orderRepository.findById(id).get();
        order.setOrderStatus("Completed");
        Order savedOrder = orderRepository.save(order);
        if(order.getOrderStatus().equals("Completed")){
            return true;
        }
        return false;
    }
}
