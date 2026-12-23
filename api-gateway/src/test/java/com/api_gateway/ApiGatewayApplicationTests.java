package com.api_gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.concurrent.LinkedBlockingQueue;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "server.address=127.0.0.1","spring.cloud.discovery.enabled=true","eureka.client.enabled=false"})
@ActiveProfiles("test")
class ApiGatewayApplicationTests {
    static HttpServer backend;
    record Payload(byte[] body,String signature,String secret,String correlation) {}
    static final LinkedBlockingQueue<Payload> received = new LinkedBlockingQueue<>();
    @LocalServerPort int port;
    final HttpClient http = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void backend(DynamicPropertyRegistry props) throws IOException {
        backend=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        backend.createContext("/",exchange->{
            try (exchange) {
                var headers=exchange.getRequestHeaders();
                received.add(new Payload(exchange.getRequestBody().readAllBytes(),
                        headers.getFirst("Stripe-Signature"),headers.getFirst("X-Service-Key"),
                        headers.getFirst("X-Correlation-ID")));
                exchange.sendResponseHeaders(200,-1);
            }
        });
        backend.start();
        props.add("spring.cloud.discovery.client.simple.instances.payment-service[0].uri",
                ()->"http://127.0.0.1:"+backend.getAddress().getPort());
    }

    @AfterAll static void close() { if (backend!=null) backend.stop(0); }

    HttpResponse<Void> post(String path,byte[] bytes) throws IOException,InterruptedException {
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path))
                .timeout(Duration.ofSeconds(30)).header("Content-Type","application/json")
                .header("Stripe-Signature","t=12345,v1=abcdef")
                .header("X-Service-Key","untrusted")
                .POST(HttpRequest.BodyPublishers.ofByteArray(bytes)).build();
        return http.send(req,HttpResponse.BodyHandlers.discarding());
    }

    @Test void forwardsWebhookUnchangedWhileProtectingCheckoutAndInternalCalls() throws Exception {
        byte[] bytes="{\n  \"name\" : \"Jos\u00e9\"\n}\n".getBytes(UTF_8);
        assertEquals(401,post("/api/v1/payment/checkout/41",bytes).statusCode());
        assertEquals(404,post("/internal/orders/41/paid",bytes).statusCode());
        assertTrue(received.isEmpty());
        var response=post("/api/v1/payment/webhook",bytes);
        assertEquals(200,response.statusCode());
        var forwarded=received.remove();
        assertArrayEquals(bytes,forwarded.body());
        assertEquals("t=12345,v1=abcdef",forwarded.signature());
        assertNull(forwarded.secret());
        assertEquals(response.headers().firstValue("X-Correlation-ID").orElseThrow(),forwarded.correlation());
    }
}
