package com.product_service.controller;

import com.product_service.configuration.ProductSecurityConfig;
import com.product_service.filter.JwtFilter;
import com.product_service.filter.JwtService;
import com.product_service.feign.AuthServiceFeignClient;
import com.product_service.service.ProductVariantService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitConfig(ProductVariantSecurityTest.Config.class)
@WebAppConfiguration
class ProductVariantSecurityTest {
    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import(ProductSecurityConfig.class)
    static class Config {
        @Bean ProductVariantService service() { return mock(ProductVariantService.class); }
        @Bean ProductVariantController controller(ProductVariantService service) {
            return new ProductVariantController(service);
        }
        @Bean JwtFilter jwtFilter() {
            return new JwtFilter(mock(JwtService.class), mock(AuthServiceFeignClient.class));
        }
    }

    @Autowired WebApplicationContext context;
    @Autowired ProductVariantService service;
    private MockMvc mvc;
    private static final String URL = "/api/v1/product/101/variants";
    private static final String BODY = "{\"brandId\":201,\"sku\":\"SKU\",\"price\":1,\"quantity\":1}";

    @BeforeEach void setup() {
        reset(service);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test void storeCanCreate() throws Exception {
        mvc.perform(post(URL).with(user("store").roles("STORE"))
                .contentType("application/json").content(BODY)).andExpect(status().isCreated());
        verify(service).create(eq(101), any());
    }
    @Test void customerCannotCreate() throws Exception {
        mvc.perform(post(URL).with(user("customer").roles("CUSTOMER"))
                .contentType("application/json").content(BODY)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
    @Test void anonymousCannotCreate() throws Exception {
        mvc.perform(post(URL).contentType("application/json").content(BODY))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
    @Test void customerCanRead() throws Exception {
        mvc.perform(get(URL).with(user("customer").roles("CUSTOMER"))).andExpect(status().isOk());
    }
    @Test void storeCanRead() throws Exception {
        mvc.perform(get(URL).with(user("store").roles("STORE"))).andExpect(status().isOk());
    }
    @Test void anonymousCannotRead() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
}
