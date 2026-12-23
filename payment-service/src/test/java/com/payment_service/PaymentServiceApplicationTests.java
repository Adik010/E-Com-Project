package com.payment_service;

import com.stripe.Stripe;
import com.stripe.StripeClient;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.*;
import tools.jackson.databind.ObjectMapper;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties={"CHECKOUT_COLLECT_PHONE=true","server.address=127.0.0.1"})
@ActiveProfiles("test")
@org.springframework.test.annotation.DirtiesContext
@EmbeddedKafka(partitions=1,topics="order-events",bootstrapServersProperty="spring.kafka.bootstrap-servers")
class PaymentServiceApplicationTests {
    private static final HttpServer fixture = startFixture();
    private static final String BASE = "http://127.0.0.1:"+fixture.getAddress().getPort();
    private static final List<String> requests = new CopyOnWriteArrayList<>();
    private static final Map<String,String> bound = new ConcurrentHashMap<>();
    private static final HttpClient client = HttpClient.newHttpClient();
    private static final String URL = "https://checkout.stripe.test/session";
    @LocalServerPort int port;
    @Autowired EmbeddedKafkaBroker kafka;
    @Autowired ObjectMapper json;
    @Autowired Notices notices;

    @TestConfiguration
    static class LocalProvider {
        @Bean @Primary StripeClient localStripe() {
            return StripeClient.builder().setApiBase(BASE).setApiKey("sk_test_dummy").build();
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry config) {
        config.add("spring.cloud.openfeign.client.config.order-service.url",()->BASE);
    }

    @AfterAll static void stop() { fixture.stop(0); }

    private static HttpServer startFixture() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
            server.createContext("/v1/checkout/sessions",PaymentServiceApplicationTests::checkout);
            server.createContext("/internal/orders",PaymentServiceApplicationTests::order);
            server.start();
            return server;
        } catch (IOException ex) { throw new ExceptionInInitializerError(ex); }
    }

    private static void checkout(HttpExchange http) throws IOException {
        if (!"Bearer sk_test_dummy".equals(http.getRequestHeaders().getFirst("Authorization"))) {
            reply(http,401,"{}");
            return;
        }
        var form = URLDecoder.decode(new String(http.getRequestBody().readAllBytes(),UTF_8),UTF_8);
        requests.add(http.getRequestMethod()+" "+http.getRequestURI()+" "+
                http.getRequestHeaders().getFirst("Idempotency-Key")+" "+form);
        reply(http,200,session("41","open",true));
    }

    private static void order(HttpExchange http) throws IOException {
        String[] parts = http.getRequestURI().getPath().split("/");
        String id=parts[3], action=parts[4];
        String sid=http.getRequestHeaders().getFirst("X-Session");
        requests.add("order "+id+" "+action);
        if (!"test-only-key".equals(http.getRequestHeaders().getFirst("X-Service-Key")) ||
                ("start".equals(action) && !"Bearer customer".equals(http.getRequestHeaders().getFirst("Authorization")))) {
            reply(http,403,"{}");
            return;
        }
        if ("bind".equals(action)) bound.putIfAbsent(id,sid);
        if (!"start".equals(action) && !Objects.equals(bound.get(id),sid)) {
            reply(http,409,"{}");
            return;
        }
        String sessionId=bound.containsKey(id)?"\""+bound.get(id)+"\"":"null";
        reply(http,200,"""
            {"amount":72500,"currency":"DZD","email":"buyer@example.com","sessionId":%s}
            """.formatted(sessionId));
    }

    private static void reply(HttpExchange http,int status,String body) throws IOException {
        byte[] bytes=body.getBytes(UTF_8);
        http.getResponseHeaders().add("Content-Type","application/json");
        http.sendResponseHeaders(status,bytes.length);
        try (var out=http.getResponseBody()) { out.write(bytes); }
    }

    private static String session(String id,String status,boolean sms) {
        return """
            {"id":"cs_test_%s","object":"checkout.session","status":"%s","mode":"payment","livemode":false,
             "payment_status":"%s","amount_total":72500,"currency":"dzd","client_reference_id":"%s",
             "metadata":%s,"customer_details":{"phone":"+15555550145","name":"Jos\u00e9"},"url":"%s"}
            """.formatted(id,status,"complete".equals(status)?"paid":"unpaid",id,
                sms?"{\"sms_notifications\":\"true\"}":"{}",URL);
    }

    private static String event(String id,boolean paid) {
        return """
            {"id":"evt_%s","object":"event","livemode":false,"api_version":"%s",
             "type":"checkout.session.%s","data":{"object":%s}}
            """.formatted(id,Stripe.API_VERSION,paid?"completed":"expired",
                session(id,paid?"complete":"expired",paid));
    }

    private static String sign(String body,long timestamp) throws Exception {
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-only".getBytes(UTF_8),"HmacSHA256"));
        byte[] digest=mac.doFinal((timestamp+"."+body).getBytes(UTF_8));
        return "t="+timestamp+",v1="+HexFormat.of().formatHex(digest);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/payment/"+path))
                .timeout(Duration.ofSeconds(20));
    }

    private HttpResponse<String> start(boolean sms) throws Exception {
        return client.send(request("checkout/41?smsNotifications="+sms)
                .header("Authorization","Bearer customer").POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private int post(String body,String signature) throws Exception {
        return client.send(request("webhook").header("Content-Type","application/json")
                .header("Stripe-Signature",signature)
                .POST(HttpRequest.BodyPublishers.ofString(body,UTF_8)).build(),
                HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private int post(String body) throws Exception {
        return post(body,sign(body,Instant.now().getEpochSecond()));
    }

    @Test void rejectsInvalidOrStaleSignaturesAndIncompatiblePayloadsBeforeContactingOrders() throws Exception {
        String body=event("51",true);
        long now=Instant.now().getEpochSecond();
        assertEquals(400,post(body+" ",sign(body,now)));
        assertEquals(400,post(body,sign(body,now-600)));
        assertEquals(400,post(body,"t,v1"));
        assertEquals(400,post("{broken"));
        assertEquals(400,post(body.replace(Stripe.API_VERSION,"2020-08-27")));
        assertEquals(400,post(body.replace("\"livemode\":false","\"livemode\":true")));
        assertEquals(400,post(body.replace("\"client_reference_id\":\"51\"","\"client_reference_id\":\"invalid\"")));
        assertEquals(200,post(body.replace("checkout.session.completed","invoice.paid")));
        assertFalse(requests.stream().anyMatch(s->s.startsWith("order 51 ")));
    }

    @Test void mismatchesCannotBindOrSettleOrders() throws Exception {
        bound.put("52","cs_test_52");
        var body=event("52",true);
        assertEquals(409,post(body.replace("72500","1")));
        assertEquals(409,post(body.replace("dzd","usd")));
        assertEquals(409,post(body.replace("\"paid\"","\"unpaid\"")));
        assertEquals(409,post(body.replace("cs_test_52","cs_other")));
        assertFalse(requests.contains("order 52 paid"));
        assertFalse(requests.contains("order 52 bind"));
        assertTrue(notices.findById(52L).isEmpty());
    }

    @Test void stripeCheckoutAndSignedWebhooksReachKafkaExactlyOnceOnReplay() throws Exception {
        var first=start(true);
        assertEquals(200,first.statusCode(),first.body());
        assertEquals(URL,first.body());
        assertEquals(URL,start(true).body());
        assertEquals(409,start(false).statusCode());
        var creates=requests.stream().filter(s->s.startsWith("POST /v1/checkout/sessions ")).toList();
        assertEquals(1,creates.size());
        String form=creates.get(0);
        assertTrue(form.contains("checkout-41 "));
        assertTrue(form.contains("customer_email=buyer@example.com"));
        assertTrue(form.contains("line_items[0][price_data][unit_amount]=72500"));
        assertTrue(form.contains("line_items[0][price_data][currency]=dzd"));
        assertTrue(form.contains("phone_number_collection[enabled]=true"));
        assertTrue(form.contains("metadata[sms_notifications]=true"));
        assertEquals("cs_test_41",bound.get("41"));
        bound.put("42","cs_test_42");
        try (var consumer=new KafkaConsumer<String,String>(Map.of("bootstrap.servers",kafka.getBrokersAsString(),
                "enable.auto.commit",false),new StringDeserializer(),new StringDeserializer())) {
            var partition=new TopicPartition("order-events",0);
            consumer.assign(List.of(partition));
            consumer.seekToBeginning(List.of(partition));
            assertEquals(200,post(event("41",true)));
            assertEquals(200,post(event("42",false)));
            var received=new HashSet<String>();
            long end=System.nanoTime()+Duration.ofSeconds(40).toNanos();
            while (received.size()<2 && System.nanoTime()<end) {
                for (var message:consumer.poll(Duration.ofMillis(500))) {
                    assertTrue(received.add(message.key()));
                    var payload=json.readTree(message.value());
                    assertEquals(message.key(),payload.path("orderId").asString());
                    assertEquals("buyer@example.com",payload.path("email").asString());
                    boolean paid=message.key().equals("41");
                    assertEquals(paid?"success":"failed",payload.path("status").asString());
                    if (paid) assertEquals("+15555550145",payload.path("mobile").asString());
                    else assertTrue(payload.path("mobile").isNull());
                    String destination=System.getenv("CHECKOUT_EVENT_DIR");
                    if (destination!=null && !destination.isBlank()) {
                        var directory=java.nio.file.Files.createDirectories(java.nio.file.Path.of(destination));
                        java.nio.file.Files.writeString(directory.resolve(paid?"paid.json":"expired.json"),
                                message.value(),UTF_8);
                    }
                }
            }
            assertEquals(Set.of("41","42"),received);
            // A consumer may observe the broker write before the producer commits the sent flag.
            long deadline=System.nanoTime()+Duration.ofSeconds(10).toNanos();
            while (!notices.findTop100BySentFalseOrderByOrderId().isEmpty() && System.nanoTime()<deadline)
                Thread.sleep(50);
            assertTrue(notices.findTop100BySentFalseOrderByOrderId().isEmpty());
            assertEquals(200,post(event("41",true)));
            assertEquals(200,post(event("42",false)));
            assertTrue(notices.findById(41L).orElseThrow().sent);
            assertTrue(notices.findById(42L).orElseThrow().sent);
            assertTrue(notices.findTop100BySentFalseOrderByOrderId().isEmpty());
        }
    }
}
