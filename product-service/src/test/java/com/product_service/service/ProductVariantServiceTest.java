package com.product_service.service;

import com.product_service.dto.CreateProductVariantRequest;
import com.product_service.entity.Brand;
import com.product_service.entity.Products;
import com.product_service.entity.ProductVariant;
import com.product_service.repository.BrandRepository;
import com.product_service.repository.ProductVariantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class ProductVariantServiceTest {
    private ProductVariantRepository variants;
    private BrandRepository brands;
    private ProductVariantService service;
    private Brand brand;

    @BeforeEach
    void setUp() {
        variants = mock(ProductVariantRepository.class);
        brands = mock(BrandRepository.class);
        service = new ProductVariantService(variants, brands);
        Products product = new Products();
        product.setId(101);
        brand = new Brand();
        brand.setId(201);
        brand.setProducts(product);
    }

    private CreateProductVariantRequest request(String sku, String price, Integer quantity) {
        return new CreateProductVariantRequest(201, sku, "i5", "8 GB", "256 GB",
                price == null ? null : new BigDecimal(price), quantity);
    }

    private void assertStatus(int status, Runnable operation) {
        assertEquals(status, assertThrows(ResponseStatusException.class,
                operation::run).getStatusCode().value());
    }

    private void mockSave() {
        when(brands.findById(201)).thenReturn(Optional.of(brand));
        when(variants.saveAndFlush(any(ProductVariant.class))).thenAnswer(invocation -> {
            ProductVariant v = invocation.getArgument(0);
            v.setId(74001L);
            return v;
        });
    }

    @Test
    void createsVariantAndNormalizesSku() {
        mockSave();
        var result = service.create(101, request(" dell-i5 ", "72832.61", 5));
        assertEquals(74001L, result.variantId());
        assertEquals("DELL-I5", result.sku());
        assertEquals(new BigDecimal("72832.61"), result.price());
        assertEquals(5, result.availableQuantity());
        assertEquals(101, result.productId());
        assertEquals(201, result.brandId());
        assertEquals("DZD", result.currency());
        assertTrue(result.active());
        verify(variants).existsBySku("DELL-I5");
        verify(variants).saveAndFlush(any(ProductVariant.class));
    }

    @Test
    void rejectsOversizedOrMultilineAttributesBeforeLoadingBrand() {
        assertStatus(400, () -> service.create(101, new CreateProductVariantRequest(
                201, "SKU", null, null, null, BigDecimal.ONE, 1, "R".repeat(101), null)));
        assertStatus(400, () -> service.create(101, new CreateProductVariantRequest(
                201, "SKU", null, null, null, BigDecimal.ONE, 1, null, "C".repeat(51))));
        assertStatus(400, () -> service.create(101, new CreateProductVariantRequest(
                201, "SKU", null, null, null, BigDecimal.ONE, 1, "ABC\n123", null)));
        verifyNoInteractions(brands, variants);
    }

    @Test
    void allowsZeroStock() {
        mockSave();
        assertEquals(0, service.create(101, request("SKU", "1.00", 0)).availableQuantity());
    }

    @Test
    void rejectsInvalidPrices() {
        for (String price : new String[]{null, "0", "-1", "1.001", "10000000000"}) {
            assertStatus(400, () -> service.create(101, request("SKU", price, 1)));
        }
        verifyNoInteractions(brands, variants);
    }

    @Test
    void rejectsInvalidStock() {
        assertStatus(400, () -> service.create(101, request("SKU", "1", -1)));
        assertStatus(400, () -> service.create(101, request("SKU", "1", null)));
        verifyNoInteractions(brands, variants);
    }

    @Test
    void rejectsInvalidSku() {
        for (String sku : new String[]{null, " ", "X".repeat(101)}) {
            assertStatus(400, () -> service.create(101, request(sku, "1", 1)));
        }
        verifyNoInteractions(brands, variants);
    }

    @Test
    void rejectsMissingBrand() {
        when(brands.findById(201)).thenReturn(Optional.empty());
        assertStatus(404, () -> service.create(101, request("SKU", "1", 1)));
        verifyNoInteractions(variants);
    }

    @Test
    void rejectsWrongProduct() {
        when(brands.findById(201)).thenReturn(Optional.of(brand));
        assertStatus(400, () -> service.create(102, request("SKU", "1", 1)));
        verifyNoInteractions(variants);
    }

    @Test
    void rejectsDuplicateSku() {
        when(brands.findById(201)).thenReturn(Optional.of(brand));
        when(variants.existsBySku("SKU")).thenReturn(true);
        assertStatus(409, () -> service.create(101, request(" sku ", "1", 1)));
        verify(variants, never()).saveAndFlush(any(ProductVariant.class));
    }

    @Test
    void rejectsMissingVariant() {
        when(variants.findById(99L)).thenReturn(Optional.empty());
        assertStatus(404, () -> service.getVariant(99L));
    }

    @Test
    void listsMappedVariants() {
        ProductVariant v = new ProductVariant();
        v.setId(74001L);
        v.setBrand(brand);
        v.setSku("SKU");
        v.setPrice(BigDecimal.ONE);
        v.setQuantity(3);
        when(variants.findActiveByProductId(101)).thenReturn(List.of(v));
        var result = service.listActive(101);
        assertEquals(1, result.size());
        assertEquals(74001L, result.get(0).variantId());
        assertEquals(3, result.get(0).availableQuantity());
    }
}
