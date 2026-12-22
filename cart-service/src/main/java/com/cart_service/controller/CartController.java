package com.cart_service.controller;
import com.cart_service.dto.AddToCartRequest;
import com.cart_service.entity.Cart;
import com.cart_service.repository.CartRepository;
import com.cart_service.service.CartService;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.List;

@CrossOrigin(exposedHeaders="X-CART-ID")
@RestController
@RequestMapping("/api/v1/cart")
public class CartController {
    private final CartService cartService;
    private final CartRepository carts;
    public CartController(CartService cartService, CartRepository carts) {
        this.cartService = cartService; this.carts = carts;
    }
    public record Item(Long id, Long variantId, Long productId, Long brandId, Integer quantity, BigDecimal price) {}
    public record View(String uuid, long version, Long userId, List<Item> items, BigDecimal subtotal, String currency) {}
    public record Quantity(int quantity) {}
    private View view(Cart cart) {
        var items = cart.getItems().stream().map(i -> new Item(i.getId(), i.getVariantId(), i.getProductId(), i.getBrandId(), i.getQuantity(), i.getPrice())).toList();
        var subtotal = items.stream().map(i -> i.price().multiply(BigDecimal.valueOf(i.quantity()))).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new View(cart.getUuid(), cart.getVersion(), cart.getUserId(), items, subtotal, "DZD");
    }
    @PostMapping("/add")
    public ResponseEntity<View> add(@RequestHeader(value="X-CART-ID", required=false) String uuid,
                                    @RequestHeader(value="Authorization", required=false) String token, @RequestBody AddToCartRequest request) {
        Cart cart = cartService.addToCart(uuid, request, token);
        return ResponseEntity.ok().header("X-CART-ID", cart.getUuid()).body(view(cart));
    }
    @GetMapping("/{uuid}")
    @Transactional(readOnly=true)
    public View get(@PathVariable String uuid, @RequestHeader(value="Authorization", required=false) String token) {
        return view(cartService.get(uuid, token));
    }
    public record MergeRequest(String guestUuid, String targetUuid) {}
    @PostMapping("/merge")
    public ResponseEntity<View> merge(@RequestBody MergeRequest request, @RequestHeader("Authorization") String token) {
        Cart cart = cartService.merge(request.guestUuid(), request.targetUuid(), token);
        return ResponseEntity.ok().header("X-CART-ID", cart.getUuid()).body(view(cart));
    }
    @PostMapping("/{uuid}/associate")
    public ResponseEntity<View> associate(@PathVariable String uuid, @RequestHeader("Authorization") String token) {
        Cart cart = cartService.associate(uuid, token);
        return ResponseEntity.ok().header("X-CART-ID", cart.getUuid()).body(view(cart));
    }
    @GetMapping("/{uuid}/validate")
    public View validate(@PathVariable String uuid, @RequestHeader(value="Authorization", required=false) String token) {
        return view(cartService.validateCheckout(uuid, token));
    }
    @PatchMapping("/{uuid}/items/{itemId}")
    public View update(@PathVariable String uuid, @PathVariable Long itemId,
                       @RequestHeader(value="Authorization", required=false) String token, @RequestBody Quantity request) {
        return view(cartService.update(uuid, itemId, request.quantity(), token));
    }
    @DeleteMapping("/{uuid}/items/{itemId}")
    public View remove(@PathVariable String uuid, @PathVariable Long itemId, @RequestHeader(value="Authorization", required=false) String token) {
        return view(cartService.remove(uuid, itemId, token));
    }
    @DeleteMapping("/{uuid}/checkout/{version}")
    public void checkout(@PathVariable String uuid, @PathVariable long version, @RequestHeader("Authorization") String token) {
        cartService.checkout(uuid, version, token);
    }

    @DeleteMapping("/{uuid}/clear")
    public void clear(@PathVariable String uuid, @RequestHeader(value="Authorization", required=false) String token) { cartService.clear(uuid, token); }
}
