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
        cart.touch(); return carts.save(cart);
    }
    @Transactional
    public Cart update(String uuid, Long itemId, int quantity, String token) {
        if (quantity <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Positive quantity required");
        Cart cart = locked(uuid, optionalCustomer(token));
        var item = item(cart, itemId);
        var variant = validate(item.getVariantId(), token);
        checkStock(variant, quantity);
        item.setQuantity(quantity); item.setPrice(variant.price());
        cart.touch(); return carts.save(cart);
    }
    @Transactional
    public Cart remove(String uuid, Long itemId, String token) {
        Cart cart = locked(uuid, optionalCustomer(token)); cart.getItems().remove(item(cart, itemId)); cart.touch(); return carts.save(cart);
    }
    @Transactional
    public void clear(String uuid, String token) {
        Cart cart = locked(uuid, optionalCustomer(token)); cart.getItems().clear(); cart.touch(); carts.save(cart);
    }
    @Transactional
    public void checkout(String uuid, long version, String token) {
        Cart cart = locked(uuid, customer(token));
        if (cart.getVersion()!=version) throw new ResponseStatusException(HttpStatus.CONFLICT,"Cart changed");
        cart.getItems().clear();
        cart.touch();
    }

    private java.util.Map<Long,ProductClient.Variant> batch(Cart cart, String token) {
        var ids = cart.getItems().stream().map(CartItem::getVariantId).distinct().toList();
        if (ids.stream().anyMatch(java.util.Objects::isNull) || ids.size()>200)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid cart");
        if (ids.isEmpty()) return java.util.Map.of();
        if (ids.size()==1) return java.util.Map.of(ids.get(0),validate(ids.get(0),token));
        var result = new java.util.HashMap<Long,ProductClient.Variant>();
        for (var v : products.batch(ids,token)) {
            if (v.price()==null || v.price().signum()<=0 || v.availableQuantity()==null
                    || !"DZD".equals(v.currency()) || result.put(v.variantId(),v)!=null)
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }
        if (!result.keySet().equals(new java.util.HashSet<>(ids))) throw new ResponseStatusException(HttpStatus.CONFLICT);
        return result;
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
        var snapshots = batch(cart, token);
        for (CartItem item : cart.getItems()) {
            var variant = snapshots.get(item.getVariantId());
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
        cart.touch(); return carts.save(cart);
    }
    private org.springframework.transaction.support.TransactionTemplate transactions;

    @org.springframework.beans.factory.annotation.Autowired
    void configureTransactions(org.springframework.transaction.PlatformTransactionManager manager) {
        transactions = new org.springframework.transaction.support.TransactionTemplate(manager);
    }

    public Cart merge(String guestUuid, String targetUuid, String token) {
        Long owner = customer(token);
        if (guestUuid == null || targetUuid == null || guestUuid.equals(targetUuid))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Distinct cart identifiers required");
        // Acquire locks in stable order to reduce deadlocks.
        var before = owned(carts.fetchForMerge(guestUuid).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND)), null);
        long version = before.getVersion();
        var snapshots = batch(before, token);
        return transactions.execute(status -> applyMerge(guestUuid, targetUuid, owner, version, snapshots));
    }

    private Cart applyMerge(String guestUuid, String targetUuid, Long owner, long version,
                            java.util.Map<Long,ProductClient.Variant> snapshots) {
        boolean guestFirst = guestUuid.compareTo(targetUuid) < 0;
        Cart first = locked(guestFirst ? guestUuid : targetUuid, guestFirst ? null : owner);
        Cart second = locked(guestFirst ? targetUuid : guestUuid, guestFirst ? owner : null);
        Cart guest = guestFirst ? first : second;
        Cart target = guestFirst ? second : first;
        if (guest.getVersion()!=version) throw new ResponseStatusException(HttpStatus.CONFLICT,"Guest cart changed");
        for (CartItem source : guest.getItems()) {
            var variant = snapshots.get(source.getVariantId());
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
        target.touch();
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
