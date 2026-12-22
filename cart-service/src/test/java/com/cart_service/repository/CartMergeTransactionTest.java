package com.cart_service.repository;

import com.cart_service.entity.*;
import com.cart_service.feign.*;
import com.cart_service.service.CartService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="CART_TEST_MYSQL",matches="true")
class CartMergeTransactionTest {
    @Configuration
    @EnableTransactionManagement
    @EnableJpaRepositories(basePackageClasses=CartRepository.class)
    static class Config {
        @Bean LocalContainerEntityManagerFactoryBean entityManagerFactory() {
            var f=new LocalContainerEntityManagerFactoryBean();
            f.setDataSource(new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + System.getenv().getOrDefault("MYSQL_TEST_PORT","3306") + "/cart_ci","cart_ci",System.getenv("CART_TEST_PASSWORD")));
            f.setPackagesToScan("com.cart_service.entity");
            f.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            f.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto","create-drop"));
            return f;
        }
        @Bean JpaTransactionManager transactionManager(jakarta.persistence.EntityManagerFactory f) { return new JpaTransactionManager(f); }
        @Bean ProductClient products(){return mock(ProductClient.class);}
        @Bean IdentityClient identities(){return mock(IdentityClient.class);}
        @Bean CartService service(CartRepository r,ProductClient p,IdentityClient i){return new CartService(r,p,i);}
    }
    @Test void failedMergeRollsBackEarlierItemChanges() {
        try(var ctx=new AnnotationConfigApplicationContext(Config.class)){
            var repo=ctx.getBean(CartRepository.class);
            var tx=new TransactionTemplate(ctx.getBean(JpaTransactionManager.class));
            var products=ctx.getBean(ProductClient.class);
            var identities=ctx.getBean(IdentityClient.class);
            String token="Bearer test";
            when(identities.me(token)).thenReturn(new IdentityClient.Identity(7L,"ROLE_CUSTOMER"));
            // First validation succeeds; second fails, regardless of collection ordering.
            when(products.batch(org.mockito.ArgumentMatchers.anyList(),eq(token))).thenAnswer(i -> {
                java.util.List<Long> ids = i.getArgument(0);
                return ids.stream().map(id -> new ProductClient.Variant(id,101L,201L,BigDecimal.TEN,
                        id.equals(ids.get(0))?10:0,true,"DZD")).toList();
            });
            tx.executeWithoutResult(status->{
                Cart guest=new Cart(); guest.setUuid("guest");
                add(guest,1L); add(guest,2L); repo.save(guest);
                Cart target=new Cart(); target.setUuid("target"); target.setUserId(7L);
                add(target,1L); add(target,2L); repo.save(target);
            });
            assertEquals(409,assertThrows(ResponseStatusException.class,()->ctx.getBean(CartService.class).merge("guest","target",token)).getStatusCode().value());
            tx.executeWithoutResult(status->{
                Cart guest=repo.findByUuid("guest").orElseThrow();
                Cart target=repo.findByUuid("target").orElseThrow();
                assertEquals(2,guest.getItems().size());
                assertEquals(2,target.getItems().size());
                assertTrue(target.getItems().stream().allMatch(i->i.getQuantity()==1 && i.getPrice().compareTo(BigDecimal.ONE)==0));
            });
        }
    }
    private static void add(Cart c,Long variant){
        CartItem i=new CartItem(); i.setCart(c); i.setVariantId(variant); i.setProductId(101L); i.setBrandId(201L); i.setQuantity(1); i.setPrice(BigDecimal.ONE); c.getItems().add(i);
    }
}
