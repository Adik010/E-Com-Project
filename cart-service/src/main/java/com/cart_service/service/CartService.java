package com.cart_service.service;
import com.cart_service.dto.AddToCartRequest;
import com.cart_service.entity.*;
import com.cart_service.repository.CartRepository;
import com.cart_service.feign.ProductClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;

@Service
public class CartService {
    private final CartRepository carts;
    private final ProductClient products;
    public CartService(CartRepository carts, ProductClient products) {
        this.carts = carts; this.products = products;
    }
    @Transactional
    public Cart addToCart(String uuid, AddToCartRequest request, String token) {
        if (request.getVariantId() == null || request.getQuantity() == null || request.getQuantity() <= 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Variant and positive quantity required");
        var variant = validate(request.getVariantId(), token);
        Cart cart;
        if (uuid == null || uuid.isBlank()) {
            cart = new Cart(); cart.setUuid(UUID.randomUUID().toString());
        } else cart = locked(uuid);
        var item = cart.getItems().stream().filter(i -> request.getVariantId().equals(i.getVariantId())).findFirst().orElse(null);
        long quantity = (long) request.getQuantity() + (item == null ? 0 : item.getQuantity());
        checkStock(variant, quantity);
        if (item == null) {
            item = new CartItem(); item.setCart(cart); item.setVariantId(variant.variantId());
            item.setProductId(variant.productId()); item.setBrandId(variant.brandId());
            cart.getItems().add(item);
        }
        item.setQuantity((int) quantity); item.setPrice(variant.price());
        return carts.save(cart);
    }
    @Transactional
    public Cart update(String uuid, Long itemId, int quantity, String token) {
        if (quantity <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Positive quantity required");
        Cart cart = locked(uuid);
        var item = item(cart, itemId);
        var variant = validate(item.getVariantId(), token);
        checkStock(variant, quantity);
        item.setQuantity(quantity); item.setPrice(variant.price());
        return carts.save(cart);
    }
    @Transactional
    public Cart remove(String uuid, Long itemId) {
        Cart cart = locked(uuid); cart.getItems().remove(item(cart, itemId)); return carts.save(cart);
    }
    @Transactional
    public void clear(String uuid) {
        Cart cart = locked(uuid); cart.getItems().clear(); carts.save(cart);
    }
    private Cart locked(String uuid) {
        return carts.lockByUuid(uuid).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cart not found"));
    }
    private CartItem item(Cart cart, Long id) {
        return cart.getItems().stream().filter(i -> id.equals(i.getId())).findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Item not found"));
    }
    private ProductClient.Variant validate(Long id, String token) {
        if (id == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Legacy item must be replaced");
        if (token == null || token.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        ProductClient.Variant v;
        try { v = products.variant(id, token); }
        catch (feign.FeignException e) {
            throw new ResponseStatusException(e.status() == 404 ? HttpStatus.NOT_FOUND :
                e.status() == 401 || e.status() == 403 ? HttpStatus.UNAUTHORIZED : HttpStatus.SERVICE_UNAVAILABLE,
                "Product validation failed");
        }
        if (v == null || !id.equals(v.variantId()) || v.price() == null || v.price().signum() <= 0
                || v.availableQuantity() == null || !"DZD".equals(v.currency()))
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Invalid product response");
        return v;
    }
    private void checkStock(ProductClient.Variant v, long quantity) {
        if (!v.active() || quantity > v.availableQuantity())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient stock or inactive variant");
    }
}
