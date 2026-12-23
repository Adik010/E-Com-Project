package com.product_service;

import com.product_service.repository.ProductVariantRepository;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Entity
class StockHold {
    @Id Long orderId;
    String state;
    @ElementCollection
    @CollectionTable(name="hold_line", joinColumns=@JoinColumn(name="order_id"))
    @MapKeyColumn(name="variant_id")
    @Column(name="units")
    Map<Long,Integer> lines = new TreeMap<>();
}

@Entity
@Table(indexes=@Index(name="idx_history",columnList="variant_id,changed_at"))
class PriceHistory {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(name="variant_id") Long variantId;
    BigDecimal previousPrice;
    BigDecimal price;
    @Column(name="changed_at") java.time.Instant changedAt;
}

@RestController
public class Inventory {
    @PersistenceContext EntityManager em;
    private final ProductVariantRepository variants;
    @Value("${INTERNAL_KEY:}") String key;
    public Inventory(ProductVariantRepository variants) { this.variants = variants; }

    public record Line(Long variantId, int quantity, BigDecimal price) {}

    @PutMapping("/internal/stock/{id}/{action}")
    // Avoid InnoDB gap locks on absent hold IDs while serializing stock rows.
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void change(@RequestHeader("X-Service-Key") String secret, @PathVariable Long id,
                       @PathVariable String action, @RequestBody List<Line> lines) {
        if (key.isBlank() || !key.equals(secret)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        StockHold hold = em.find(StockHold.class,id,LockModeType.PESSIMISTIC_WRITE);
        if (hold == null) {
            hold = new StockHold();
            hold.orderId = id;
            if (action.equals("release")) {
                // Fence a reserve request that is still in flight.
                hold.state = "release";
            } else {
                if (!action.equals("reserve") || lines.isEmpty() || lines.size()>200) throw conflict();
                hold.state = "reserve";
                for (var line : lines.stream().sorted(Comparator.comparing(Line::variantId)).toList()) {
                    var v = variants.lock(line.variantId()).orElseThrow(Inventory::conflict);
                    if (!v.isActive() || line.quantity()<=0 || v.getQuantity()<line.quantity()
                            || v.getPrice().compareTo(line.price())!=0
                            || hold.lines.put(v.getId(),line.quantity())!=null) throw conflict();
                    v.setQuantity(v.getQuantity()-line.quantity());
                }
            }
            em.persist(hold);
        } else if (!hold.state.equals(action)) {
            if (!hold.state.equals("reserve") || !Set.of("release","confirm").contains(action)) throw conflict();
            if (action.equals("release")) {
                new TreeMap<>(hold.lines).forEach((variantId,units)->{
                    var v = variants.lock(variantId).orElseThrow(Inventory::conflict);
                    v.setQuantity(Math.addExact(v.getQuantity(),units));
                });
            }
            hold.state = action;
        }
    }

    public static void recordPrice(EntityManager em,com.product_service.entity.ProductVariant v,BigDecimal amount) {
        if (v.getPrice().compareTo(amount)==0) return;
        var history = new PriceHistory();
        history.variantId=v.getId();
        history.previousPrice=v.getPrice();
        history.price=amount;
        history.changedAt=java.time.Instant.now();
        em.persist(history);
    }

    static ResponseStatusException conflict() { return new ResponseStatusException(HttpStatus.CONFLICT); }
}
