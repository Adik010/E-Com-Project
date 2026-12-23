package com.order_service;

import com.order_service.entity.Order;
import com.order_service.repository.OrderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties={"server.address=127.0.0.1","INTERNAL_KEY=test-only-key"})
@ActiveProfiles("test")
class OrderServiceApplicationTests {
    @Autowired OrderRepository orders;
    @Autowired ObjectMapper json;
    @MockitoBean StockClient stock;
    @MockitoBean CustomerClient customers;
    @LocalServerPort int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private static final String KEY = "test-only-key";

    private Long checkout() throws Exception {
        var order = new Order();
        order.setOrderStatus("CREATED");
        order.setUserId(7L);
        order.setEmail("buyer@example.com");
        order.setTotalAmount(new BigDecimal("123.45"));
        order.setCurrency("DZD");
        order.setCreatedAt(Instant.now());
        var id = orders.saveAndFlush(order).getId();
        when(customers.me("Bearer test")).thenReturn(new CustomerClient.Customer(7L,"ROLE_CUSTOMER",order.getEmail()));
        assertEquals(403,call(id,"start",null,"wrong").statusCode());
        assertEquals(200,call(id,"start",null,KEY).statusCode());
        return id;
    }

    private HttpResponse<String> call(Long id,String action,String session,String key) throws Exception {
        var uri=URI.create("http://127.0.0.1:"+port+"/internal/orders/"+id+"/"+action);
        var req=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                .PUT(HttpRequest.BodyPublishers.noBody()).header("X-Service-Key",key);
        if ("start".equals(action)) req.header("Authorization","Bearer test");
        if (session!=null) req.header("X-Session",session);
        return http.send(req.build(),HttpResponse.BodyHandlers.ofString());
    }

    @Test void onlyBoundSessionMaySettleAndRetriesAreReadOnly() throws Exception {
        var id=checkout();
        for (var action : List.of("verify","paid","expired"))
            assertEquals(409,call(id,action,"cs_unbound",KEY).statusCode());
        assertNull(orders.findById(id).orElseThrow().getSessionId());
        assertEquals(200,call(id,"bind","cs_test",KEY).statusCode());
        long version=orders.findById(id).orElseThrow().getVersion();
        for (var action : List.of("verify","bind","paid","expired"))
            assertEquals(409,call(id,action,"cs_foreign",KEY).statusCode());
        var quote=json.readTree(call(id,"verify","cs_test",KEY).body());
        assertEquals(12345,quote.path("amount").asLong());
        assertEquals("DZD",quote.path("currency").asText());
        assertEquals("cs_test",quote.path("sessionId").asText());
        assertEquals(version,orders.findById(id).orElseThrow().getVersion());
        verifyNoInteractions(stock);
        for (var action : List.of("paid","verify","paid"))
            assertEquals(200,call(id,action,"cs_test",KEY).statusCode());
        assertEquals(409,call(id,"expired","cs_test",KEY).statusCode());
        assertEquals("PAID",orders.findById(id).orElseThrow().getOrderStatus());
        verify(stock).change(KEY,id,"confirm",List.of());
        verifyNoMoreInteractions(stock);
    }

    @Test void expirationReleasesOnceAndRejectsLaterCompletion() throws Exception {
        var id=checkout();
        for (var action : List.of("bind","verify","expired","verify","expired"))
            assertEquals(200,call(id,action,"cs_expired",KEY).statusCode());
        assertEquals(409,call(id,"paid","cs_expired",KEY).statusCode());
        assertEquals("CANCELLED",orders.findById(id).orElseThrow().getOrderStatus());
        verify(stock).change(KEY,id,"release",List.of());
        verifyNoMoreInteractions(stock);
    }
}
