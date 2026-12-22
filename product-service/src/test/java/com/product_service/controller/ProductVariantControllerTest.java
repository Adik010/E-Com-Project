package com.product_service.controller;

import com.product_service.dto.CreateProductVariantRequest;
import com.product_service.dto.ProductVariantDto;
import com.product_service.service.ProductVariantService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProductVariantControllerTest {
    private ProductVariantService service;
    private MockMvc mvc;
    private final ProductVariantDto dto = new ProductVariantDto(74001L, 101, 201,
            "DELL-I5", "i5", "8 GB", "256 GB", new BigDecimal("72832.61"), 5, true, "DZD");
    private static final String BASE = "/api/v1/product";
    private static final String BODY = """
            {"brandId":201,"sku":"DELL-I5","price":72832.61,"quantity":5}
            """;

    @BeforeEach
    void setup() {
        service = mock(ProductVariantService.class);
        mvc = MockMvcBuilders.standaloneSetup(new ProductVariantController(service))
                .setControllerAdvice(new ProductVariantExceptionHandler()).build();
    }

    @Test
    void createsVariant() throws Exception {
        when(service.create(eq(101), any(CreateProductVariantRequest.class))).thenReturn(dto);
        mvc.perform(post(BASE + "/101/variants").contentType("application/json").content(BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value(201))
                .andExpect(jsonPath("$.data.variantId").value(74001))
                .andExpect(jsonPath("$.data.currency").value("DZD"));
        verify(service).create(eq(101), argThat(r -> r.brandId() == 201 && r.quantity() == 5
                && "DELL-I5".equals(r.sku())));
    }

    @Test
    void listsVariants() throws Exception {
        when(service.listActive(101)).thenReturn(List.of(dto));
        mvc.perform(get(BASE + "/101/variants")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].sku").value("DELL-I5"));
    }

    @Test
    void retrievesVariant() throws Exception {
        when(service.getVariant(74001L)).thenReturn(dto);
        mvc.perform(get(BASE + "/variants/74001")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableQuantity").value(5));
    }

    @Test
    void missingVariantReturns404() throws Exception {
        when(service.getVariant(99L)).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Variant not found"));
        mvc.perform(get(BASE + "/variants/99")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Variant not found"));
    }

    @Test
    void invalidDataReturns400() throws Exception {
        when(service.create(eq(101), any())).thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid variant data"));
        mvc.perform(post(BASE + "/101/variants").contentType("application/json").content(BODY))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void duplicateConstraintReturns409() throws Exception {
        when(service.create(eq(101), any())).thenThrow(new DataIntegrityViolationException("duplicate",
                new SQLException("Duplicate entry for key 'uk_product_variant_sku'", "23000", 1062)));
        mvc.perform(post(BASE + "/101/variants").contentType("application/json").content(BODY))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("SKU already exists"));
    }

    @Test
    void unrelatedIntegrityErrorReturns500() throws Exception {
        when(service.create(eq(101), any())).thenThrow(new DataIntegrityViolationException("private database details"));
        mvc.perform(post(BASE + "/101/variants").contentType("application/json").content(BODY))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Unable to persist variant"));
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        mvc.perform(post(BASE + "/101/variants").contentType("application/json").content("{"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
