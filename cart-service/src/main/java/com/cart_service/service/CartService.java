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
    private final com.cart_service.feign.IdentityClient identities;
    public CartService(CartRepository carts, ProductClient products, com.cart_service.feign.IdentityClient identities) {
        this.carts = carts; this.products = products; this.identities = identities;
    }
    @Transactional
    public Cart addToCart(String uuid, AddToCartRequest request, String token) {
        if (request.getVariantId() == null || request.getQuantity() == null || request.getQuantity() <= 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Variant and positive quantity required");
        Long owner = optionalCustomer(token);
        var variant = validate(request.getVariantId(), token);
        Cart cart;
        if (uuid == null || uuid.isBlank()) {
            cart = new Cart(); cart.setUuid(UUID.randomUUID().toString()); cart.setUserId(owner);
        } else cart = locked(uuid, owner);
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
        Cart cart = locked(uuid, optionalCustomer(token));
        var item = item(cart, itemId);
        var variant = validate(item.getVariantId(), token);
        checkStock(variant, quantity);
        item.setQuantity(quantity); item.setPrice(variant.price());
        return carts.save(cart);
    }
    @Transactional
    public Cart remove(String uuid, Long itemId, String token) {
        Cart cart = locked(uuid, optionalCustomer(token)); cart.getItems().remove(item(cart, itemId)); return carts.save(cart);
    }
    @Transactional
    public void clear(String uuid, String token) {
        Cart cart = locked(uuid, optionalCustomer(token)); cart.getItems().clear(); carts.save(cart);
    }
    private Cart locked(String uuid, Long owner) {
        return owned(carts.lockByUuid(uuid).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cart not found")), owner);
    }
    @Transactional(readOnly=true)
    public Cart get(String uuid, String token) {
        Long owner = optionalCustomer(token);
        Cart cart = owned(carts.findByUuid(uuid).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cart not found")), owner);
        cart.getItems().size();
        return cart;
    }
    @Transactional(readOnly=true)
    public Cart validateCheckout(String uuid, String token) {
        Long owner = customer(token);
        Cart cart = owned(carts.findByUuid(uuid).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Cart not found")), owner);
        if (cart.getItems().isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Empty cart");
        for (CartItem item : cart.getItems()) {
            var variant = validate(item.getVariantId(), token);
            checkStock(variant, item.getQuantity());
            if (variant.price().compareTo(item.getPrice()) != 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Price changed; refresh item quantity before checkout");
        }
        return cart;
    }
    private Cart owned(Cart cart, Long owner) {
        if (!java.util.Objects.equals(owner, cart.getUserId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Cart not found");
        return cart;
    }
    @Transactional
    public Cart associate(String uuid, String token) {
        Long owner = customer(token);
        Cart cart = locked(uuid, null);
        cart.setUserId(owner);
        cart.setUuid(UUID.randomUUID().toString());
        return carts.save(cart);
    }
    @Transactional
    public Cart merge(String guestUuid, String targetUuid, String token) {
        Long owner = customer(token);
        if (guestUuid == null || targetUuid == null || guestUuid.equals(targetUuid))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Distinct cart identifiers required");
        // Acquire locks in stable order to reduce deadlocks.
        boolean guestFirst = guestUuid.compareTo(targetUuid) < 0;
        Cart first = locked(guestFirst ? guestUuid : targetUuid, guestFirst ? null : owner);
        Cart second = locked(guestFirst ? targetUuid : guestUuid, guestFirst ? owner : null);
        Cart guest = guestFirst ? first : second;
        Cart target = guestFirst ? second : first;
        for (CartItem source : guest.getItems()) {
            var variant = validate(source.getVariantId(), token);
            var destination = target.getItems().stream()
                .filter(i -> source.getVariantId().equals(i.getVariantId())).findFirst().orElse(null);
            long quantity = (long) source.getQuantity() + (destination == null ? 0 : destination.getQuantity());
            checkStock(variant, quantity);
            if (destination == null) {
                destination = new CartItem();
                destination.setCart(target);
                destination.setVariantId(variant.variantId());
                destination.setProductId(variant.productId());
                destination.setBrandId(variant.brandId());
                target.getItems().add(destination);
            }
            destination.setQuantity((int) quantity);
            destination.setPrice(variant.price());
        }
        carts.delete(guest);
        return carts.save(target);
    }
    private Long optionalCustomer(String token) {
        return token == null ? null : customer(token);
    }
    private Long customer(String token) {
        if (token == null || !token.startsWith("Bearer ")) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        com.cart_service.feign.IdentityClient.Identity identity;
        try { identity = identities.me(token); }
        catch (feign.FeignException e) {
            throw new ResponseStatusException(e.status() == 401 || e.status() == 403 ? HttpStatus.UNAUTHORIZED : HttpStatus.SERVICE_UNAVAILABLE, "Identity verification failed");
        }
        if (identity == null || identity.id() == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (!"ROLE_CUSTOMER".equals(identity.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return identity.id();
    }
    private CartItem item(Cart cart, Long id) {
        return cart.getItems().stream().filter(i -> id.equals(i.getId())).findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Item not found"));
    }
    private ProductClient.Variant validate(Long id, String token) {
        if (id == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Legacy item must be replaced");
        ProductClient.Variant v;
        try { v = token == null ? java.util.Optional.ofNullable(products.publicVariant(id)).map(ProductClient.PublicVariant::data).orElse(null) : products.variant(id, token); }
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
