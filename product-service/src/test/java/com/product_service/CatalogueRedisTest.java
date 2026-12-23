package com.product_service;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.product_service.dto.UserDto;
import com.product_service.feign.AuthServiceFeignClient;
import com.product_service.entity.Brand;
import com.product_service.entity.Products;
import com.product_service.entity.ProductVariant;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;

// Run only against an isolated Redis. This test uses database 3 on loopback.
@EnabledIfEnvironmentVariable(named="REDIS_TEST_PORT", matches="[0-9]+")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
        "catalogue.cache.enabled=true",
        "server.address=127.0.0.1",
        "spring.data.redis.connect-timeout=2s",
        "spring.data.redis.timeout=2s",
        "spring.data.redis.url=redis://127.0.0.1:${REDIS_TEST_PORT}/3",
        "spring.datasource.url=jdbc:h2:mem:catalogueRedis;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.show-sql=false"
})
class CatalogueRedisTest {
    @Autowired private StringRedisTemplate redis;
    @Autowired private LettuceConnectionFactory factory;
    @Autowired private EntityManager em;
    @Autowired private TransactionTemplate tx;
    @LocalServerPort private int port;
    @MockitoBean AuthServiceFeignClient identity;
    @org.springframework.beans.factory.annotation.Value("${JWT_SECRET}") private String testKey;
    private final HttpClient client = HttpClient.newHttpClient();
    private static final String GENERATION = "catalogue:generation";
    private static final String CATALOGUE = "/api/v1/product/catalogue";
    private String details;
    private Long variantId;

    @BeforeEach
    void seed() {
        assertEquals(3, factory.getDatabase());
        redis.opsForValue().set(GENERATION, UUID.randomUUID().toString());
        tx.executeWithoutResult(status -> {
            var product = new Products();
            product.setName("Caf\u00e9");
            em.persist(product);
            details = "/api/v1/product/" + product.getId();
            var brand = new Brand();
            brand.setProducts(product);
            brand.setName("Devices");
            em.persist(brand);
            var variant = new ProductVariant();
            variant.setBrand(brand);
            variant.setSku(UUID.randomUUID().toString());
            variant.setQuantity(12);
            variant.setPrice(BigDecimal.TEN);
            em.persist(variant);
            variantId = variant.getId();
        });
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15)).header("X-Correlation-ID", "redis-integration");
    }

    private HttpResponse<String> send(HttpRequest.Builder request, int status) throws Exception {
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(status, response.statusCode(), response.body());
        assertEquals("redis-integration", response.headers().firstValue("X-Correlation-ID").orElseThrow());
        assertEquals("nosniff", response.headers().firstValue("X-Content-Type-Options").orElseThrow());
        return response;
    }

    private String read(String path) throws Exception {
        return send(request(path), 200).body();
    }

    private void reserve() throws Exception {
        String line = """
            [{"variantId":%d,"quantity":1,"price":10}]
            """.formatted(variantId);
        send(request("/internal/stock/" + variantId + "/reserve").header("Content-Type","application/json")
                .header("X-Service-Key","test-only-key").PUT(HttpRequest.BodyPublishers.ofString(line)), 200);
    }

    @Test
    void cacheHitsRespectSecurityAndStockChanges() throws Exception {
        String generation = redis.opsForValue().get(GENERATION);
        String page = read(CATALOGUE);
        String detail = read(details);
        assertTrue(page.contains("Caf\u00e9"), page);
        assertTrue(detail.contains("Caf\u00e9"), detail);
        for (String path : new String[] {CATALOGUE, details}) {
            String key = "catalogue:" + generation + ":" + path + "?";
            assertEquals(path.equals(CATALOGUE) ? page : detail, redis.opsForValue().get(key));
            long ttl = redis.getExpire(key);
            assertTrue(ttl > 0 && ttl <= 30);
        }

        // Bypass the service once to distinguish a Redis hit from a second SQL read.
        tx.executeWithoutResult(status -> em.find(ProductVariant.class, variantId).setQuantity(8));
        assertEquals(page, read(CATALOGUE));
        assertEquals(detail, read(details));
        assertTrue(read(CATALOGUE + "?brand=Devices").contains("\"stock\":8"));
        send(request(CATALOGUE).header("Authorization", "Bearer invalid"), 401);
        send(request(details).header("Accept", "text/xml"), 406);
        // Checkout must see current stock and leave anonymous catalogue entries alone.
        var customer = new UserDto();
        customer.setRole("ROLE_CUSTOMER");
        String token = "Bearer " + JWT.create().withSubject("customer").sign(Algorithm.HMAC256(testKey));
        org.mockito.Mockito.when(identity.getUserByUsername("customer", token)).thenReturn(customer);
        var validation = send(request("/api/v1/product/internal/variants/batch")
                .header("Content-Type", "application/json").header("Authorization", token)
                .POST(HttpRequest.BodyPublishers.ofString("[" + variantId + "]")), 200);
        assertTrue(validation.body().contains("\"availableQuantity\":8"));
        assertEquals(generation, redis.opsForValue().get(GENERATION));

        reserve();
        assertNotEquals(generation, redis.opsForValue().get(GENERATION));
        assertTrue(read(details).contains("\"availableQuantity\":7"));
        assertTrue(read(CATALOGUE).contains("\"stock\":7"));
    }

    @Test
    void redisOutageFallsBackToSqlAndInvalidatesOnRecovery() throws Exception {
        String cached = read(details);
        assertTrue(cached.contains("\"availableQuantity\":12"));
        int originalPort = factory.getPort();
        // Interrupt only this application's Redis connection. Leave the server running.
        int closedPort;
        try (var socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            closedPort = socket.getLocalPort();
        }
        try {
            reconnect(closedPort);
            assertThrows(DataAccessException.class, () -> redis.opsForValue().get(GENERATION));
            reserve();
            assertTrue(read(details).contains("\"availableQuantity\":11"));
        } finally {
            reconnect(originalPort);
        }
        assertTrue(read(details).contains("\"availableQuantity\":11"));
        String key = "catalogue:" + redis.opsForValue().get(GENERATION) + ":" + details + "?";
        assertEquals(read(details), redis.opsForValue().get(key));
    }

    private void reconnect(int port) {
        factory.stop();
        factory.getStandaloneConfiguration().setPort(port);
        factory.start();
    }
}