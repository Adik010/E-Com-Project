package com.product_service.controller;

import com.product_service.entity.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ElectronicsCatalogueTest {
    @Autowired EntityManager em;
    @Autowired CatalogueController catalogue;
    @Autowired CatalogueAdminController admin;
    @Autowired ProductVariantController variants;
    @Autowired ProductDetailsController details;

    @Test void sharedReferenceIsSearchableAndDistinctFromEachSellableSku() throws Exception {
        var category = new Category();
        category.setName("Informatique");
        em.persist(category);
        var sub = new SubCategory();
        sub.setName("Portables");
        sub.setCategory(category);
        em.persist(sub);
        var product = new Products();
        product.setName("Demo laptop");
        product.setSubCategory(sub);
        em.persist(product);
        var brand = new Brand();
        brand.setName("Demo");
        brand.setPrice(BigDecimal.TEN);
        brand.setProducts(product);
        em.persist(brand);

        var mvc = MockMvcBuilders.standaloneSetup(variants, catalogue, details, admin).build();
        String body = """
                {"brandId":%d,"sku":"%s","price":100,"quantity":2,"manufacturerReference":" M_24 ",
                 "color":"%s","processor":"i5","ram":"8 GB","storage":"512 GB"}
                """;
        for (String color : new String[]{"Noir", "Bleu"}) {
            mvc.perform(post("/api/v1/product/{id}/variants", product.getId())
                    .contentType("application/json").content(body.formatted(brand.getId(), "Store-" + color, color)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.data.manufacturerReference").value("M_24"));
        }
        em.clear();
        mvc.perform(get("/api/v1/product/catalogue").param("keyword", "m_24"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].categoryId").value(category.getId()))
                .andExpect(jsonPath("$.data.items[0].sku").value("STORE-NOIR"))
                .andExpect(jsonPath("$.data.items[0].manufacturerReference").value("M_24"))
                .andExpect(jsonPath("$.data.items[0].processor").value("i5"))
                .andExpect(jsonPath("$.data.items[0].ram").value("8 GB"))
                .andExpect(jsonPath("$.data.items[0].storage").value("512 GB"))
                .andExpect(jsonPath("$.data.items[1].color").value("Bleu"));
        mvc.perform(get("/api/v1/product/{id}", product.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.variants[0].manufacturerReference").value("M_24"))
                .andExpect(jsonPath("$.data.variants[0].color").value("Noir"));

        Long id = em.createQuery("select v.id from ProductVariant v where v.sku = 'STORE-NOIR'", Long.class)
                .getSingleResult();
        mvc.perform(patch("/api/v1/product/admin/variants/{id}", id)
                        .contentType("application/json").content("{\"manufacturerReference\":\"MX24\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.color").value("Noir"));
        // The underscore in the search term must be a literal, not a SQL wildcard.
        mvc.perform(get("/api/v1/product/catalogue").param("keyword", "m_24"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].sku").value("STORE-BLEU"));
    }
}
