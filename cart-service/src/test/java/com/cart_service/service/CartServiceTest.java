package com.cart_service.service;
import com.cart_service.dto.AddToCartRequest;
import com.cart_service.entity.*;
import com.cart_service.feign.*;
import com.cart_service.repository.CartRepository;
import org.junit.jupiter.api.*;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CartServiceTest {
    private CartRepository carts;
    private ProductClient products;
    private IdentityClient identities;
    private CartService service;
    private final String token = "Bearer test";
    @BeforeEach void setup() {
        carts = mock(CartRepository.class);
        products = mock(ProductClient.class);
        identities = mock(IdentityClient.class);
        service = new CartService(carts, products, identities);
        when(identities.me(token)).thenReturn(new IdentityClient.Identity(7L, "ROLE_CUSTOMER"));
        when(carts.save(any(Cart.class))).thenAnswer(i -> i.getArgument(0));
        when(products.variant(1L, token)).thenReturn(new ProductClient.Variant(1L, 101L, 201L, new BigDecimal("72832.61"), 3, true, "DZD"));
        when(products.variant(2L, token)).thenReturn(new ProductClient.Variant(2L, 101L, 201L, new BigDecimal("88165.79"), 3, true, "DZD"));
    }
    private AddToCartRequest request(long id, int quantity) {
        var r = new AddToCartRequest();
        r.setVariantId(id); r.setQuantity(quantity); r.setPrice(BigDecimal.ONE);
        return r;
    }
    private Cart existing() {
        Cart c = service.addToCart(null, request(1,1), token);
        when(carts.lockByUuid(c.getUuid())).thenReturn(Optional.of(c));
        return c;
    }
    @Test void differentVariantsRemainSeparate() {
        Cart c = existing();
        service.addToCart(c.getUuid(), request(2,1), token);
        assertEquals(2,c.getItems().size());
        assertEquals(new BigDecimal("88165.79"),c.getItems().get(1).getPrice());
    }
    @Test void sameVariantMerges() {
        Cart c = existing();
        service.addToCart(c.getUuid(), request(1,2), token);
        assertEquals(1,c.getItems().size());
        assertEquals(3,c.getItems().get(0).getQuantity());
    }
    @Test void ignoresClientPriceAndAssignsOwner() {
        Cart c = existing();
        assertEquals(7L,c.getUserId());
        assertEquals(new BigDecimal("72832.61"),c.getItems().get(0).getPrice());
    }
    @Test void rejectsCombinedQuantityAboveStock() {
        Cart c = existing();
        var e = assertThrows(ResponseStatusException.class, () -> service.addToCart(c.getUuid(), request(1,3), token));
        assertEquals(409,e.getStatusCode().value());
        assertEquals(1,c.getItems().get(0).getQuantity());
    }
    @Test void rejectsOtherCustomer() {
        Cart c = existing();
        when(identities.me(token)).thenReturn(new IdentityClient.Identity(8L,"ROLE_CUSTOMER"));
        assertEquals(404,assertThrows(ResponseStatusException.class, () -> service.clear(c.getUuid(),token)).getStatusCode().value());
        assertEquals(1,c.getItems().size());
    }
    @Test void rejectsNonCustomer() {
        when(identities.me(token)).thenReturn(new IdentityClient.Identity(7L,"ROLE_STORE"));
        assertEquals(403,assertThrows(ResponseStatusException.class, () -> service.addToCart(null,request(1,1),token)).getStatusCode().value());
        verifyNoInteractions(products);
    }
    @Test void rejectsInvalidQuantity() {
        assertEquals(400,assertThrows(ResponseStatusException.class, () -> service.addToCart(null,request(1,0),token)).getStatusCode().value());
        verifyNoInteractions(products);
    }
    @Test void checkoutAcceptsCurrentPriceAndStock() {
        Cart c = existing();
        when(carts.findByUuid(c.getUuid())).thenReturn(Optional.of(c));
        assertSame(c,service.validateCheckout(c.getUuid(),token));
    }
    @Test void checkoutRejectsPriceChange() {
        Cart c = existing();
        when(carts.findByUuid(c.getUuid())).thenReturn(Optional.of(c));
        when(products.variant(1L,token)).thenReturn(new ProductClient.Variant(1L,101L,201L,new BigDecimal("80000"),3,true,"DZD"));
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.validateCheckout(c.getUuid(),token)).getStatusCode().value());
    }
    @Test void checkoutRejectsUnavailableStock() {
        Cart c = existing();
        when(carts.findByUuid(c.getUuid())).thenReturn(Optional.of(c));
        when(products.variant(1L,token)).thenReturn(new ProductClient.Variant(1L,101L,201L,new BigDecimal("72832.61"),0,true,"DZD"));
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.validateCheckout(c.getUuid(),token)).getStatusCode().value());
    }
    @Test void checkoutRejectsEmptyCart() {
        Cart c = existing();
        c.getItems().clear();
        when(carts.findByUuid(c.getUuid())).thenReturn(Optional.of(c));
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.validateCheckout(c.getUuid(),token)).getStatusCode().value());
    }
    private Cart guest() {
        when(products.publicVariant(1L)).thenReturn(new ProductClient.PublicVariant(
            new ProductClient.Variant(1L,101L,201L,new BigDecimal("72832.61"),3,true,"DZD")));
        return service.addToCart(null,request(1,1),null);
    }
    @Test void guestUsesAuthoritativePrice() {
        Cart c=guest();
        assertNull(c.getUserId());
        assertEquals(new BigDecimal("72832.61"),c.getItems().get(0).getPrice());
        verifyNoInteractions(identities);
    }
    @Test void guestCannotAccessOwnedCart() {
        Cart c=existing();
        when(carts.findByUuid(c.getUuid())).thenReturn(Optional.of(c));
        assertEquals(404,assertThrows(ResponseStatusException.class,()->service.get(c.getUuid(),null)).getStatusCode().value());
    }
    @Test void associationRotatesGuestCredential() {
        Cart c=guest();
        String old=c.getUuid();
        when(carts.lockByUuid(old)).thenReturn(Optional.of(c));
        assertSame(c,service.associate(old,token));
        assertEquals(7L,c.getUserId());
        assertNotEquals(old,c.getUuid());
    }
    @Test void guestCannotCheckout() {
        Cart c=guest();
        assertEquals(401,assertThrows(ResponseStatusException.class,()->service.validateCheckout(c.getUuid(),null)).getStatusCode().value());
    }
    @Test void mergeCombinesSameVariant() {
        Cart target=existing();
        Cart source=guest();
        service.configureTransactions(mock(org.springframework.transaction.PlatformTransactionManager.class));
        when(carts.fetchForMerge(source.getUuid())).thenReturn(Optional.of(source));
        when(carts.lockByUuid(source.getUuid())).thenReturn(Optional.of(source));
        assertSame(target,service.merge(source.getUuid(),target.getUuid(),token));
        assertEquals(1,target.getItems().size());
        assertEquals(2,target.getItems().get(0).getQuantity());
        verify(carts).delete(source);
    }
    @Test void mergeRejectsExcessStock() {
        Cart target=existing();
        Cart source=guest();
        source.getItems().get(0).setQuantity(3);
        service.configureTransactions(mock(org.springframework.transaction.PlatformTransactionManager.class));
        when(carts.fetchForMerge(source.getUuid())).thenReturn(Optional.of(source));
        when(carts.lockByUuid(source.getUuid())).thenReturn(Optional.of(source));
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.merge(source.getUuid(),target.getUuid(),token)).getStatusCode().value());
        verify(carts,never()).delete(any(Cart.class));
        assertEquals(1,target.getItems().get(0).getQuantity());
    }
    @Test void mergeRejectsForeignTarget() {
        Cart target=existing();
        Cart source=guest();
        target.setUserId(8L);
        service.configureTransactions(mock(org.springframework.transaction.PlatformTransactionManager.class));
        when(carts.fetchForMerge(source.getUuid())).thenReturn(Optional.of(source));
        when(carts.lockByUuid(source.getUuid())).thenReturn(Optional.of(source));
        assertEquals(404,assertThrows(ResponseStatusException.class,()->service.merge(source.getUuid(),target.getUuid(),token)).getStatusCode().value());
        verify(carts,never()).delete(any(Cart.class));
    }

    @Test void staleCheckoutPreservesEdits() {
        Cart cart=existing();
        long version=cart.getVersion();
        service.addToCart(cart.getUuid(),request(1,1),token);
        assertEquals(409,assertThrows(ResponseStatusException.class,
                ()->service.checkout(cart.getUuid(),version,token)).getStatusCode().value());
        assertEquals(2,cart.getItems().get(0).getQuantity());
    }

    @Test void checkoutBatchesDistinctVariants() {
        Cart cart=existing();
        service.addToCart(cart.getUuid(),request(2,1),token);
        when(carts.findByUuid(cart.getUuid())).thenReturn(Optional.of(cart));
        var ids=java.util.List.of(1L,2L);
        when(products.batch(ids,token)).thenReturn(java.util.List.of(
            new ProductClient.Variant(2L,101L,201L,new BigDecimal("88165.79"),3,true,"DZD"),
            new ProductClient.Variant(1L,101L,201L,new BigDecimal("72832.61"),3,true,"DZD")));
        clearInvocations(products);
        service.validateCheckout(cart.getUuid(),token);
        verify(products).batch(ids,token);
        verifyNoMoreInteractions(products);
    }
}
