package com.product_service.controller;

import com.product_service.entity.Products;
import com.product_service.repository.ProductsRepository;
import com.product_service.service.ProductVariantService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.Optional;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProductDetailsControllerTest {
    @Test void returnsDetails() throws Exception {
        var products = mock(ProductsRepository.class);
        var variants = mock(ProductVariantService.class);
        var product = new Products();
        product.setId(101);
        product.setName("Latitude");
        when(products.findById(101)).thenReturn(Optional.of(product));
        when(variants.listActive(101)).thenReturn(List.of());
        MockMvcBuilders.standaloneSetup(new ProductDetailsController(products, variants)).build()
            .perform(get("/api/v1/product/101"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(101))
            .andExpect(jsonPath("$.data.name").value("Latitude"))
            .andExpect(jsonPath("$.data.variants").isArray());
        verify(variants).listActive(101);
    }
    @Test void missingProductReturns404() throws Exception {
        var products = mock(ProductsRepository.class);
        var variants = mock(ProductVariantService.class);
        when(products.findById(99)).thenReturn(Optional.empty());
        MockMvcBuilders.standaloneSetup(new ProductDetailsController(products, variants)).build()
            .perform(get("/api/v1/product/99")).andExpect(status().isNotFound());
        verifyNoInteractions(variants);
    }
}
