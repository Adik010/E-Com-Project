package com.product_service.controller;
import com.product_service.entity.*;
import com.product_service.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CatalogueAdminControllerTest {
    private ProductsRepository products;
    private SubCategoryRepository subcategories;
    private ProductVariantRepository variants;
    private CatalogueAdminController controller;
    @BeforeEach void setup() {
        products = mock(ProductsRepository.class);
        subcategories = mock(SubCategoryRepository.class);
        variants = mock(ProductVariantRepository.class);
        controller = new CatalogueAdminController(products, subcategories, mock(BrandRepository.class), variants);
    }
    @Test void createsProduct() {
        var sub = new SubCategory(); sub.setId(2);
        when(subcategories.findById(2)).thenReturn(Optional.of(sub));
        when(products.save(any(Products.class))).thenAnswer(i -> { Products p=i.getArgument(0); p.setId(101); return p; });
        var result = controller.create(new CatalogueAdminController.ProductRequest(" Latitude ",2));
        assertEquals(101,result.getData().id());
        assertEquals("Latitude",result.getData().name());
    }
    @Test void rejectsBlankName() {
        assertEquals(400,assertThrows(ResponseStatusException.class, () -> controller.create(new CatalogueAdminController.ProductRequest(" ",2))).getStatusCode().value());
        verifyNoInteractions(products);
    }
    @Test void updatesInventory() {
        var v = new ProductVariant(); v.setId(1L);
        when(variants.findById(1L)).thenReturn(Optional.of(v));
        var result = controller.inventory(1L,new CatalogueAdminController.InventoryRequest(0,new BigDecimal("100.00"),false));
        assertEquals(0,result.getData().quantity());
        assertFalse(result.getData().active());
        verify(variants).saveAndFlush(v);
    }
    @Test void rejectsNegativeStock() {
        when(variants.findById(1L)).thenReturn(Optional.of(new ProductVariant()));
        assertEquals(400,assertThrows(ResponseStatusException.class, () -> controller.inventory(1L,new CatalogueAdminController.InventoryRequest(-1,null,null))).getStatusCode().value());
        verify(variants,never()).saveAndFlush(any());
    }

    @Test void patchTrimsPreservesAndClearsOptionalAttributesWithoutChangingSku() {
        var v = new ProductVariant();
        v.setSku("STORE-1");
        v.setManufacturerReference("M-10");
        when(variants.findById(1L)).thenReturn(Optional.of(v));
        var result = controller.inventory(1L,
                new CatalogueAdminController.InventoryRequest(null, null, null, null, "  Bleu  "));
        assertEquals("M-10", result.getData().manufacturerReference());
        assertEquals("Bleu", result.getData().color());
        controller.inventory(1L, new CatalogueAdminController.InventoryRequest(null, null, null, " M-20 ", ""));
        assertEquals("M-20", v.getManufacturerReference());
        assertNull(v.getColor());
        assertEquals("STORE-1", v.getSku());
    }

    @Test void rejectsInvalidReferenceDuringPatch() {
        when(variants.findById(1L)).thenReturn(Optional.of(new ProductVariant()));
        var request = new CatalogueAdminController.InventoryRequest(null, null, null, "X".repeat(101), null);
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.inventory(1L, request)).getStatusCode().value());
        verify(variants, never()).saveAndFlush(any());
    }
}
