package com.notification_service.kafka;


import com.notification_service.dto.OrderEvent;
import com.notification_service.service.EmailService;
import com.notification_service.service.SmsService;
import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
public class NotificationConsumer {

    private final EmailService emailService;
    private final SmsService smsService;

    private final org.springframework.data.redis.core.StringRedisTemplate redis;
    private final tools.jackson.databind.ObjectMapper mapper;

    public NotificationConsumer(EmailService emailService,SmsService smsService,
            org.springframework.data.redis.core.StringRedisTemplate redis,tools.jackson.databind.ObjectMapper mapper) {
        this.emailService=emailService;
        this.smsService=smsService;
        this.redis=redis;
        this.mapper=mapper;
    }

    @KafkaListener(topics="order-events",groupId="notification-group")
    public void consume(String payload) {
        OrderEvent event;
        try { event = mapper.readValue(payload,OrderEvent.class); }
        catch (tools.jackson.core.JacksonException invalid) {
            throw new IllegalArgumentException("Malformed order event",invalid);
        }
        if (event==null || event.getOrderId()<=0 || event.getEmail()==null || !event.getEmail().contains("@")
                || !("success".equals(event.getStatus()) || "failed".equals(event.getStatus())))
            throw new IllegalArgumentException("Invalid order event");
        String key="delivery:"+event.getOrderId()+":"+event.getStatus();
        String message="Order "+event.getOrderId()+" payment "+event.getStatus();
        deliver(key+":email",()->emailService.sendEmail(event.getEmail(),"Order update",message));
        if (event.getMobile()!=null && !event.getMobile().isBlank())
            deliver(key+":sms",()->smsService.sendSms(event.getMobile(),message));
    }

    private void deliver(String key,Runnable send) {
        var values=redis.opsForValue();
        if (!Boolean.TRUE.equals(values.setIfAbsent(key,"sending",java.time.Duration.ofMinutes(2)))) {
            if ("done".equals(values.get(key))) return;
            throw new IllegalStateException("Delivery in progress");
        }
        try {
            send.run();
            values.set(key,"done",java.time.Duration.ofDays(30));
        } catch (RuntimeException e) {
            redis.delete(key);
            throw e;
        }
    }
}
