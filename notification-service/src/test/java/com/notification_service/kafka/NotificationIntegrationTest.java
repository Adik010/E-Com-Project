package com.notification_service.kafka;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import com.sun.net.httpserver.HttpServer;
import com.notification_service.config.TwilioConfig.SmsTransport;
import com.twilio.http.Request;
import com.twilio.http.Response;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.time.Duration;
import java.util.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="REDIS_TEST_PORT", matches="[0-9]+")
@SpringBootTest(properties={
    "spring.kafka.listener.auto-startup=true",
    "spring.mail.host=127.0.0.1",
    "spring.mail.username=orders@example.test",
    "spring.mail.password=local-dummy",
    "notification.mail.from=orders@example.test",
    "spring.mail.properties.mail.smtp.auth=true",
    "spring.mail.properties.mail.smtp.starttls.enable=false",
    "spring.mail.properties.mail.smtp.starttls.required=false",
    "twilio.account.sid=AC00000000000000000000000000000000",
    "twilio.auth.token=dummy",
    "twilio.phone.number=+15555550123",
    "logging.level.root=WARN"
})
@ActiveProfiles("test")
@EmbeddedKafka(partitions=1, topics={"order-events","order-events.DLT"},
    bootstrapServersProperty="spring.kafka.bootstrap-servers")
@Import(NotificationIntegrationTest.LocalSms.class)
@DirtiesContext
class NotificationIntegrationTest {
    static final String PREFIX = "delivery:test:" + UUID.randomUUID();
    static final String SID = "AC00000000000000000000000000000000";
    static final GreenMail smtp = new GreenMail(new ServerSetup(0, "127.0.0.1", "smtp"));
    static final List<String> requests = new CopyOnWriteArrayList<>();
    static HttpServer sms;

    @DynamicPropertySource
    static void endpoints(DynamicPropertyRegistry properties) throws IOException {
        properties.add("spring.data.redis.url", () -> "redis://127.0.0.1:" + System.getenv("REDIS_TEST_PORT") + "/4");
        properties.add("notification.delivery-prefix", () -> PREFIX);
        smtp.start();
        smtp.setUser("orders@example.test", "orders@example.test", "local-dummy");
        properties.add("spring.mail.port", () -> smtp.getSmtp().getPort());
        // Only the local endpoint can receive messages. The first request simulates provider throttling.
        sms = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        sms.createContext("/2010-04-01/Accounts/"+SID+"/Messages.json", exchange -> {
            try (exchange) {
                var basic = Base64.getEncoder().encodeToString((SID+":dummy").getBytes(UTF_8));
                if (!"POST".equals(exchange.getRequestMethod())
                        || !("Basic "+basic).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                    exchange.sendResponseHeaders(401, -1);
                    return;
                }
                requests.add(URLDecoder.decode(new String(exchange.getRequestBody().readAllBytes(), UTF_8), UTF_8));
                boolean throttled = requests.size()==1;
                String response = throttled
                    ? """
                      {"code":20429,"message":"Test rate limit","status":429}
                      """
                    : """
                      {"sid":"SM00000000000000000000000000000000","status":"queued"}
                      """;
                byte[] body = response.getBytes(UTF_8);
                exchange.getResponseHeaders().set("Content-Type","application/json");
                exchange.sendResponseHeaders(throttled ? 429 : 201, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        sms.start();
    }

    @AfterAll
    static void closeEndpoints() {
        if (sms != null) sms.stop(0);
        smtp.stop();
    }

    // Exercise the SDK's request encoding and response parser over HTTP, only changing its destination.
    @TestConfiguration
    static class LocalSms {
        @Bean
        @Primary
        SmsTransport localTransport() {
            return new SmsTransport() {
                @Override
                public Response makeRequest(Request request) {
                    var local = new Request(request.getMethod(), "http://127.0.0.1:"
                            +sms.getAddress().getPort()+URI.create(request.getUrl()).getRawPath());
                    local.setAuth(request.getUsername(), request.getPassword());
                    local.getPostParams().putAll(request.getPostParams());
                    return super.makeRequest(local);
                }
            };
        }
    }

    @Autowired EmbeddedKafkaBroker broker;
    @Autowired KafkaTemplate<Object,Object> producer;
    @Autowired StringRedisTemplate redis;

    @Test
    void replayAfterSmsFailureDoesNotResendEmailAndPoisonEventReachesDlt() throws Exception {
        String directory = System.getenv("CHECKOUT_EVENT_DIR");
        String emailKey = PREFIX+":41:success:email";
        String smsKey = PREFIX+":41:success:sms";
        String expiredKey = PREFIX+":42:failed:email";
        String paid = directory == null ? """
            {"orderId":41,"email":"buyer@example.com","mobile":"+15555550145","status":"success"}
            """ : Files.readString(Path.of(directory, "paid.json"));
        String expired = directory == null ? """
            {"orderId":42,"email":"buyer@example.com","mobile":null,"status":"failed"}
            """ : Files.readString(Path.of(directory, "expired.json"));
        var malformed = "{broken-json";
        var opts = Map.<String,Object>of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBrokersAsString(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.GROUP_ID_CONFIG, UUID.randomUUID().toString());
        try (var dlt = new KafkaConsumer<>(opts, new StringDeserializer(), new StringDeserializer())) {
            dlt.subscribe(List.of("order-events.DLT"));
            for (String payload : List.of(paid,paid,expired,expired,malformed)) {
                producer.send("order-events",payload.equals(expired)?"42":"41",payload).get(15,TimeUnit.SECONDS);
            }
            var rejected = new ArrayList<String>();
            long until = System.nanoTime()+TimeUnit.SECONDS.toNanos(45);
            while (rejected.isEmpty() && System.nanoTime()<until) {
                for (var record : dlt.poll(Duration.ofMillis(500))) {
                    assertEquals("41",record.key());
                    if (!malformed.equals(record.value())) {
                        var header = record.headers().lastHeader(org.springframework.kafka.support.KafkaHeaders.DLT_EXCEPTION_STACKTRACE);
                        fail(header == null ? "Unexpected dead letter" : new String(header.value(),UTF_8));
                    }
                    rejected.add(record.value());
                }
            }
            assertEquals(List.of(malformed),rejected);
            assertEquals("done",redis.opsForValue().get(emailKey));
            assertEquals("done",redis.opsForValue().get(smsKey));
            assertTrue(redis.getExpire(emailKey)>0);
            assertTrue(redis.getExpire(smsKey)>0);
            assertEquals("done",redis.opsForValue().get(expiredKey));
            var mails = smtp.getReceivedMessages();
            assertEquals(2,mails.length);
            var bodies = new HashSet<String>();
            for (var mail : mails) {
                assertEquals("orders@example.test",mail.getFrom()[0].toString());
                assertEquals("buyer@example.com",mail.getAllRecipients()[0].toString());
                assertEquals("Order update",mail.getSubject());
                bodies.add(mail.getContent().toString().strip());
            }
            assertEquals(Set.of("Order 41 payment success","Order 42 payment failed"),bodies);
            assertEquals(2,requests.size());
            for (var body : requests) {
                assertTrue(body.contains("Body=Order 41 payment success"));
                assertTrue(body.contains("To=+15555550145"));
                assertTrue(body.contains("From=+15555550123"));
            }
        } finally {
            redis.delete(List.of(emailKey,smsKey,expiredKey));
        }
    }
}
