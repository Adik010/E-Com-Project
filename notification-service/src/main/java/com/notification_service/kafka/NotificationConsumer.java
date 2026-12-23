package com.notification_service.kafka;

import com.notification_service.dto.OrderEvent;
import com.notification_service.service.EmailService;
import com.notification_service.service.SmsService;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;

@Service
public class NotificationConsumer {
    @org.springframework.beans.factory.annotation.Value("${notification.delivery-prefix:delivery}")
    private String prefix = "delivery";

    private final EmailService emailService;
    private final SmsService smsService;
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public NotificationConsumer(EmailService emailService, SmsService smsService,
                                StringRedisTemplate redis, ObjectMapper mapper) {
        this.emailService = emailService;
        this.smsService = smsService;
        this.redis = redis;
        this.mapper = mapper;
    }

    @KafkaListener(topics="order-events", groupId="${spring.kafka.consumer.group-id}")
    public void consume(String payload) {
        OrderEvent event;
        try { event = mapper.readValue(payload, OrderEvent.class); }
        catch (JacksonException invalid) {
            throw new IllegalArgumentException("Malformed order event", invalid);
        }
        if (event == null || event.getOrderId() <= 0 || !isSingleAddress(event.getEmail())
                || !("success".equals(event.getStatus()) || "failed".equals(event.getStatus()))) {
            throw new IllegalArgumentException("Invalid order event");
        }
        String mobile = event.getMobile();
        boolean textRequested = mobile != null && !mobile.isBlank();
        if (textRequested && !mobile.matches("[+][1-9][0-9]{7,14}")) {
            throw new IllegalArgumentException("Invalid SMS recipient");
        }
        String key = prefix + ":" + event.getOrderId() + ":" + event.getStatus();
        String message = "Order " + event.getOrderId() + " payment " + event.getStatus();
        deliver(key + ":email", () -> emailService.sendEmail(event.getEmail(), "Order update", message));
        if (textRequested) deliver(key + ":sms", () -> smsService.sendSms(mobile, message));
    }

    private static boolean isSingleAddress(String email) {
        if (email == null || email.indexOf('\r') >= 0 || email.indexOf('\n') >= 0) return false;
        try {
            InternetAddress address = new InternetAddress(email, true);
            return !address.isGroup() && email.equals(address.getAddress());
        } catch (AddressException invalid) {
            return false;
        }
    }

    private void deliver(String key, Runnable send) {
        var values = redis.opsForValue();
        if (!Boolean.TRUE.equals(values.setIfAbsent(key, "sending", Duration.ofMinutes(2)))) {
            if ("done".equals(values.get(key))) return;
            throw new IllegalStateException("Delivery in progress");
        }
        try {
            send.run();
        } catch (RuntimeException failure) {
            redis.delete(key);
            throw failure;
        }
        // If Redis fails after delivery, keep the claim until it expires to avoid immediate duplicates.
        values.set(key, "done", Duration.ofDays(30));
    }
}
