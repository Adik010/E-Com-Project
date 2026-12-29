package com.order_service;

import com.order_service.dto.CartDto;
import com.order_service.dto.CartItemDto;
import com.order_service.entity.Order;
import com.order_service.feign.CartFeignClient;
import com.order_service.service.OrderService;
import tools.jackson.databind.JsonNode;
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
    @MockitoBean CartFeignClient carts;
    @Autowired OrderService service;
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

    private final String cartId = java.util.UUID.randomUUID().toString();
    private static final String CASH = """
            {"mode":"HOME","wilaya":"Alger","address":"Demo address",
             "phone":"0550000000","cartVersion":3,"totalAmount":2600.50}
            """;

    private void cashCart() {
        when(customers.me("Bearer test")).thenReturn(new CustomerClient.Customer(7L, "ROLE_CUSTOMER", "buyer@example.com"));
        when(customers.me("Bearer other")).thenReturn(new CustomerClient.Customer(8L, "ROLE_CUSTOMER", "other@example.com"));
        when(customers.me("Bearer staff")).thenReturn(new CustomerClient.Customer(9L, "ROLE_STORE", "store@example.com"));
        var item = new CartItemDto(11L, 4L, 1L, 2, new BigDecimal("1000.25"));
        when(carts.getCart(cartId, "Bearer test")).thenReturn(new CartDto(cartId, 3, "DZD", 7L, List.of(item)));
    }

    private JsonNode request(String path, String actor, String body, int status) throws Exception {
        var uri = URI.create("http://127.0.0.1:" + port + "/api/v1/order/" + path);
        var req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + actor)
                .header("X-CART-ID", cartId).header("Idempotency-Key", "key-" + cartId);
        if (body != null) req.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        var response = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(status, response.statusCode(), response.body());
        return status == 200 ? json.readTree(response.body()) : null;
    }

    @Test void allSupportedQuotesUseServerPricesWithoutReservingInventory() throws Exception {
        cashCart();
        for (String wilaya : List.of("Setif", "Alger")) {
            for (String mode : List.of("HOME", "PICKUP")) {
                String body = "{\"mode\":\"" + mode + "\",\"wilaya\":\"" + wilaya + "\"}";
                var quote = request("quote", "test", body, 200);
                int fee = mode.equals("HOME") && wilaya.equals("Alger") ? 600 : 0;
                assertEquals(fee, quote.path("deliveryFee").asInt());
                assertEquals(2000.50 + fee, quote.path("totalAmount").asDouble());
                assertEquals(3, quote.path("cartVersion").asLong());
                assertEquals("DZD", quote.path("currency").asText());
            }
        }
        verifyNoInteractions(stock);
        verify(carts, never()).clearCart(anyLong(), anyString(), anyString());
    }

    @Test void staleAndInvalidCashRequestsHaveNoSideEffects() throws Exception {
        cashCart();
        long before = orders.count();
        request("cash", "test", CASH.replace("2600.50", "1"), 409);
        request("cash", "test", CASH.replace(":3,", ":2,"), 409);
        for (String body : List.of("{}", CASH.replace("HOME", "EXPRESS"), CASH.replace("Alger", "Oran"),
                CASH.replace("0550000000", "1234"), CASH.replace("Demo address", "  "),
                CASH.replace("2600.50", "2600.501"), CASH.replace(":3,", ":3.9,"),
                CASH.replace("Demo address", "x".repeat(201)))) {
            request("cash", "test", body, 400);
        }
        request("cash", "staff", CASH, 403);
        request("cash", "other", CASH, 409);
        assertEquals(before, orders.count());
        verifyNoInteractions(stock);
        verify(carts, never()).clearCart(anyLong(), anyString(), anyString());
    }

    @Test void cashReplayReturnsOriginalSnapshotAndOnlyOwnerCanCancel() throws Exception {
        cashCart();
        var receipt = request("cash", "test", CASH, 200);
        long id = receipt.path("orderId").asLong();
        assertEquals("PENDING_CONFIRMATION", receipt.path("status").asText());
        assertEquals("CASH", receipt.path("paymentMethod").asText());
        assertEquals(2600.50, receipt.path("totalAmount").asDouble());
        var stored = orders.findById(id).orElseThrow();
        assertEquals("Demo address", stored.getDeliveryAddress());
        assertEquals("0550000000", stored.getDeliveryPhone());
        assertEquals(id, request("cash", "test", CASH, 200).path("orderId").asLong());
        request("cash", "test", CASH.replace("Demo address", "Changed address"), 409);
        request("place", "test", "", 409);
        assertEquals(409, call(id, "start", null, KEY).statusCode());
        var status = request(Long.toString(id), "test", null, 200);
        for (String field : List.of("phone", "address", "email", "requestKey", "cartUuid", "sessionId")) {
            assertFalse(status.has(field));
        }
        request(Long.toString(id), "other", null, 404);
        request(id + "/cancel", "other", "", 404);
        request(id + "/confirm", "test", "", 403);
        request(id + "/collect", "staff", "", 409);
        for (int i = 0; i < 2; i++) {
            assertEquals("CANCELLED", request(id + "/cancel", "test", "", 200).path("status").asText());
        }
        request(id + "/confirm", "staff", "", 409);
        request("cash", "test", CASH, 409);
        verify(carts).clearCart(3L, cartId, "Bearer test");
        verify(stock).change(KEY, id, "reserve", List.of(new StockClient.Line(11L, 2, new BigDecimal("1000.25"))));
        verify(stock).change(KEY, id, "release", List.of());
        verifyNoMoreInteractions(stock);
    }

    @Test void onlyStaffCanConfirmThenRecordCollectionOnce() throws Exception {
        cashCart();
        String pickup = CASH.replace("HOME", "PICKUP").replace("2600.50", "2000.50")
                .replace("0550000000", "+213550000000");
        long id = request("cash", "test", pickup, 200).path("orderId").asLong();
        assertEquals("CONFIRMED", request(id + "/confirm", "staff", "", 200).path("status").asText());
        request(id + "/cancel", "test", "", 409);
        request(id + "/collect", "test", "", 403);
        for (int i = 0; i < 2; i++) {
            assertEquals("COLLECTED", request(id + "/collect", "staff", "", 200).path("status").asText());
        }
        assertEquals("COLLECTED", request(Long.toString(id), "test", null, 200).path("status").asText());
        verify(stock).change(KEY, id, "confirm", List.of());
        verify(stock, never()).change(anyString(), anyLong(), eq("release"), anyList());
    }

    @Test void unconfirmedCashUsesItsOwnExpiryWindow() throws Exception {
        cashCart();
        long id = request("cash", "test", CASH, 200).path("orderId").asLong();
        var order = orders.findById(id).orElseThrow();
        order.setCreatedAt(Instant.now().minus(Duration.ofHours(2)));
        order = orders.saveAndFlush(order);
        service.recover();
        assertEquals("PENDING_CONFIRMATION", orders.findById(id).orElseThrow().getOrderStatus());
        order.setCreatedAt(Instant.now().minus(Duration.ofHours(25)));
        orders.saveAndFlush(order);
        service.recover();
        assertEquals("CANCELLED", orders.findById(id).orElseThrow().getOrderStatus());
        verify(stock).change(KEY, id, "release", List.of());
    }
}
