package com.product_service.repository;

import com.product_service.entity.*;
import jakarta.persistence.EntityManager;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "VARIANT_TEST_MYSQL", matches = "true")
class ProductVariantRepositoryTest {
    @Test
    void persistsVariantsAndQueriesOnlyActiveVariantsOfRequestedProduct() {
        // Separate disposable CI job; never point schema generation at application data.
        Configuration config = new Configuration();
        for (Class<?> entity : new Class<?>[]{Category.class, SubCategory.class,
                Products.class, Brand.class, Size.class, Image.class, ProductVariant.class}) {
            config.addAnnotatedClass(entity);
        }
        config.setProperty("hibernate.connection.url", "jdbc:mysql://127.0.0.1:" + System.getenv().getOrDefault("MYSQL_TEST_PORT","3306") + "/variant_ci");
        config.setProperty("hibernate.connection.username", "variant_ci");
        config.setProperty("hibernate.connection.password", System.getenv("VARIANT_TEST_PASSWORD"));
        config.setProperty("hibernate.hbm2ddl.auto", "create-drop");
        try (var factory = config.buildSessionFactory(); EntityManager em = factory.createEntityManager()) {
            em.getTransaction().begin();
            try {
                Category category = new Category();
                category.setName("Computers");
                em.persist(category);
                SubCategory sub = new SubCategory();
                sub.setName("Laptops");
                sub.setCategory(category);
                em.persist(sub);
                Brand first = brand(em, sub, "Latitude");
                Brand second = brand(em, sub, "Other laptop");
                ProductVariant active = variant(em, first, "DELL-I5", true);
                variant(em, first, "DELL-I7", false);
                variant(em, second, "OTHER-I5", true);
                em.flush();
                Long id = active.getId();
                Integer productId = first.getProducts().getId();
                Integer brandId = first.getId();
                em.clear();
                var repo = new JpaRepositoryFactory(em).getRepository(ProductVariantRepository.class);
                assertTrue(repo.existsBySku("DELL-I5"));
                assertFalse(repo.existsBySku("MISSING"));
                assertEquals(id, repo.findBySku("DELL-I5").orElseThrow().getId());
                assertEquals(2, repo.findByBrand_Id(brandId).size());
                var results = repo.findActiveByProductId(productId);
                assertEquals(1, results.size());
                assertEquals(id, results.get(0).getId());
                assertEquals(productId, results.get(0).getBrand().getProducts().getId());
                assertEquals(new BigDecimal("72832.61"), results.get(0).getPrice());
            } finally {
                if (em.getTransaction().isActive()) em.getTransaction().rollback();
            }
        }
    }

    private Brand brand(EntityManager em, SubCategory sub, String name) {
        Products product = new Products();
        product.setName(name);
        product.setSubCategory(sub);
        em.persist(product);
        Brand brand = new Brand();
        brand.setName("Dell");
        brand.setProducts(product);
        brand.setPrice(BigDecimal.ONE);
        em.persist(brand);
        return brand;
    }

    private ProductVariant variant(EntityManager em, Brand brand, String sku, boolean active) {
        ProductVariant v = new ProductVariant();
        v.setBrand(brand);
        v.setSku(sku);
        v.setPrice(new BigDecimal("72832.61"));
        v.setQuantity(5);
        v.setActive(active);
        em.persist(v);
        return v;
    }
}
