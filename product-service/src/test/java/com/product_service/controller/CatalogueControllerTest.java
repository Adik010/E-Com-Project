package com.product_service.controller;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CatalogueControllerTest {
    private final EntityManager em=mock(EntityManager.class);
    private final CatalogueController controller=new CatalogueController(em);
    @Test void rejectsNegativePage() {
        assertEquals(400,assertThrows(ResponseStatusException.class,()->controller.catalogue("",null,null,null,null,false,-1,20)).getStatusCode().value());
        verifyNoInteractions(em);
    }
    @Test void rejectsOversizedPage() {
        assertEquals(400,assertThrows(ResponseStatusException.class,()->controller.catalogue("",null,null,null,null,false,0,101)).getStatusCode().value());
        verifyNoInteractions(em);
    }
    @Test void rejectsReversedPriceRange() {
        assertEquals(400,assertThrows(ResponseStatusException.class,()->controller.catalogue("",null,null,BigDecimal.TEN,BigDecimal.ONE,false,0,20)).getStatusCode().value());
        verifyNoInteractions(em);
    }
    @Test void rejectsUnknownCategory() {
        assertEquals(404,assertThrows(ResponseStatusException.class,()->controller.subcategories(99)).getStatusCode().value());
    }
}
