package com.cart_service.controller;
import com.cart_service.entity.*;
import com.cart_service.repository.CartRepository;
import com.cart_service.service.CartService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.math.BigDecimal;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
class CartControllerTest {
    @Test void returnsVariantSubtotalAndOwner() throws Exception {
        var service=mock(CartService.class);
        var cart=new Cart(); cart.setUuid("test-cart"); cart.setUserId(7L);
        var a=new CartItem(); a.setId(1L); a.setVariantId(1L); a.setQuantity(1); a.setPrice(new BigDecimal("72832.61"));
        var b=new CartItem(); b.setId(2L); b.setVariantId(2L); b.setQuantity(1); b.setPrice(new BigDecimal("88165.79"));
        cart.getItems().add(a); cart.getItems().add(b);
        when(service.get("test-cart","Bearer test")).thenReturn(cart);
        MockMvcBuilders.standaloneSetup(new CartController(service,mock(CartRepository.class))).build()
            .perform(get("/api/v1/cart/test-cart").header("Authorization","Bearer test"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.userId").value(7))
            .andExpect(jsonPath("$.items[0].variantId").value(1))
            .andExpect(jsonPath("$.items[1].variantId").value(2))
            .andExpect(jsonPath("$.subtotal").value(160998.40))
            .andExpect(jsonPath("$.currency").value("DZD"));
    }
}
