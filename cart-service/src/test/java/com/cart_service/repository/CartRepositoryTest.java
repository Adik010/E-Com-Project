package com.cart_service.repository;
import com.cart_service.entity.*;
import jakarta.persistence.EntityManager;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CART_TEST_MYSQL",matches="true")
class CartRepositoryTest {
    @Test void pessimisticLockSerializesConcurrentUpdates() throws Exception {
        var config=new Configuration().addAnnotatedClass(Cart.class).addAnnotatedClass(CartItem.class);
        config.setProperty("hibernate.connection.url","jdbc:mysql://127.0.0.1:" + System.getenv().getOrDefault("MYSQL_TEST_PORT","3306") + "/cart_ci");
        config.setProperty("hibernate.connection.username","cart_ci");
        config.setProperty("hibernate.connection.password",System.getenv("CART_TEST_PASSWORD"));
        config.setProperty("hibernate.hbm2ddl.auto","create-drop");
        String uuid=UUID.randomUUID().toString();
        var pool=Executors.newSingleThreadExecutor();
        try(var factory=config.buildSessionFactory(); EntityManager first=factory.createEntityManager()) {
            first.getTransaction().begin();
            Cart c=new Cart(); c.setUuid(uuid); c.setUserId(7L); first.persist(c);
            first.getTransaction().commit(); first.clear();
            first.getTransaction().begin();
            var repo=new JpaRepositoryFactory(first).getRepository(CartRepository.class);
            Cart locked=repo.lockByUuid(uuid).orElseThrow();
            locked.setUserId(8L); first.flush();
            var started=new CountDownLatch(1);
            Future<Long> result=pool.submit(()->{
                try(EntityManager second=factory.createEntityManager()) {
                    second.getTransaction().begin();
                    try {
                        var other=new JpaRepositoryFactory(second).getRepository(CartRepository.class);
                        started.countDown();
                        Long owner=other.lockByUuid(uuid).orElseThrow().getUserId();
                        second.getTransaction().commit();
                        return owner;
                    } finally { if(second.getTransaction().isActive()) second.getTransaction().rollback(); }
                }
            });
            try {
                assertTrue(started.await(10,TimeUnit.SECONDS));
                assertThrows(TimeoutException.class,()->result.get(300,TimeUnit.MILLISECONDS));
                first.getTransaction().commit();
                assertEquals(8L,result.get(10,TimeUnit.SECONDS));
            } finally { if(first.getTransaction().isActive()) first.getTransaction().rollback(); }
        } finally { pool.shutdownNow(); }
    }
}
