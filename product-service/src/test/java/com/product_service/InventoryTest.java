package com.product_service;

import com.product_service.entity.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@org.springframework.test.context.ActiveProfiles("test")
class InventoryTest {
    @Autowired EntityManager em;
    @Autowired TransactionTemplate tx;
    @Autowired Inventory inventory;

    @RepeatedTest(5) void lastUnitCanOnlyBeReservedOnce() throws Exception {
        Long id=tx.execute(status->{
            var product=new Products();
            product.setName("Phone");
            em.persist(product);
            var brand=new Brand();
            brand.setName("Example");
            brand.setProducts(product);
            em.persist(brand);
            var variant=new ProductVariant();
            variant.setBrand(brand);
            variant.setSku(java.util.UUID.randomUUID().toString());
            variant.setPrice(BigDecimal.TEN);
            variant.setQuantity(1);
            em.persist(variant);
            return variant.getId();
        });
        var lines=List.of(new Inventory.Line(id,1,BigDecimal.TEN));
        var pool=Executors.newFixedThreadPool(2);
        var gate=new CyclicBarrier(2);
        try {
            long first=id*2;
            var tasks=List.of(first,first+1).stream().map(order->pool.submit(()->{
                gate.await(10,TimeUnit.SECONDS);
                try { inventory.change("test-only-key",order,"reserve",lines); return order; }
                catch (ResponseStatusException ex) { assertEquals(409,ex.getStatusCode().value()); return 0L; }
            })).toList();
            long winner=tasks.get(0).get()+tasks.get(1).get();
            assertTrue(winner==first || winner==first+1);
            inventory.change("test-only-key",winner,"reserve",lines);
            assertEquals(0,(int) tx.execute(s->em.find(ProductVariant.class,id).getQuantity()));
            inventory.change("test-only-key",winner,"release",List.of());
            inventory.change("test-only-key",winner,"release",List.of());
            assertEquals(1,(int) tx.execute(s->em.find(ProductVariant.class,id).getQuantity()));
        } finally { pool.shutdownNow(); }
    }
}
