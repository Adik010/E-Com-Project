package com.order_service;
import com.order_service.entity.Order;
import com.order_service.service.OrderService;
import com.order_service.repository.OrderRepository;
import com.order_service.feign.CartFeignClient;
import com.order_service.dto.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderWorkflowTest {
    final OrderRepository repo=mock(OrderRepository.class);
    final StockClient stock=mock(StockClient.class);
    final CartFeignClient carts=mock(CartFeignClient.class);
    final CustomerClient customers=mock(CustomerClient.class);
    final OrderService service=new OrderService(repo,carts,stock,customers);

    OrderWorkflowTest() {
        when(customers.me("token")).thenReturn(new CustomerClient.Customer(7L,"ROLE_CUSTOMER","a@example.com"));
    }

    @Test void replayDoesNotTouchStockOrCart() {
        var previous=new Order();
        previous.setOrderStatus("CREATED");
        previous.setCartUuid("cart");
        when(repo.findByUserIdAndRequestKey(7L,"key")).thenReturn(Optional.of(previous));
        assertSame(previous,service.placeOrder("cart","token","key"));
        verifyNoInteractions(carts,stock);
    }

    @Test void staleClearCompensatesReservation() {
        var cart=new CartDto();
        cart.setUserId(7L);
        cart.setCurrency("DZD");
        cart.setUuid("cart");
        var item=new CartItemDto();
        item.setVariantId(3L);
        item.setPrice(BigDecimal.TEN);
        item.setQuantity(2);
        cart.setItems(List.of(item));
        when(carts.getCart("cart","token")).thenReturn(cart);
        when(repo.saveAndFlush(any(Order.class))).thenAnswer(i->{
            Order order=i.getArgument(0);
            order.setId(1L);
            return order;
        });
        doThrow(new IllegalStateException()).when(carts).clearCart(0L,"cart","token");
        assertThrows(IllegalStateException.class,()->service.placeOrder("cart","token","key"));
        var calls=inOrder(stock);
        calls.verify(stock).change(isNull(),eq(1L),eq("reserve"),anyList());
        calls.verify(stock).change(null,1L,"release",List.of());
    }

    @Test void abandonedUnboundSessionReleasesStock() {
        var pending=new Order();
        pending.setOrderStatus("PAYING");
        pending.setId(24L);
        when(repo.findTop100ByOrderStatusAndSessionIdIsNullAndCreatedAtBefore(eq("PAYING"),any()))
                .thenReturn(List.of(pending));
        when(repo.saveAndFlush(pending)).thenReturn(pending);
        service.recover();
        verify(stock).change(null,24L,"release",List.of());
        assertEquals("CANCELLED",pending.getOrderStatus());
    }
}
