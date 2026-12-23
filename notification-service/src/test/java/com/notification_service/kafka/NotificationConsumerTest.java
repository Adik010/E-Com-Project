package com.notification_service.kafka;

import com.notification_service.service.EmailService;
import com.notification_service.service.SmsService;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class NotificationConsumerTest {
    private static final String EVENT = """
        {"orderId":1,"email":"buyer@example.com","status":"success"}
        """;
    private final EmailService mail = mock(EmailService.class);
    private final SmsService sms = mock(SmsService.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final NotificationConsumer consumer = new NotificationConsumer(mail,sms,redis,new ObjectMapper());
    @SuppressWarnings("unchecked")
    private final ValueOperations<String,String> values = mock(ValueOperations.class);

    @Test void invalidEventsAreRejectedBeforeAnyDelivery() {
        assertThrows(IllegalArgumentException.class,()->consumer.consume("{}"));
        assertThrows(IllegalArgumentException.class,()->consumer.consume(EVENT.replace("buyer@example.com","foo@a.com,bar@a.com")));
        assertThrows(IllegalArgumentException.class,()->consumer.consume(EVENT.replace("success","pending")));
        assertThrows(IllegalArgumentException.class,()->consumer.consume(EVENT.replace("}",",\"mobile\":\"123\"}")));
        verifyNoInteractions(redis,mail,sms);
    }

    @Test void replaySkipsCompletedEmail() {
        when(redis.opsForValue()).thenReturn(values);
        String key = "delivery:1:success:email";
        when(values.setIfAbsent(eq(key),eq("sending"),any(Duration.class))).thenReturn(true,false);
        when(values.get(key)).thenReturn("done");
        consumer.consume(EVENT);
        consumer.consume(EVENT);
        verify(mail,times(1)).sendEmail(eq("buyer@example.com"),anyString(),anyString());
        verifyNoInteractions(sms);
    }

    @Test void retainLeaseIfRecordingDeliveryFails() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.setIfAbsent(anyString(),eq("sending"),any(Duration.class))).thenReturn(true);
        doThrow(new IllegalStateException()).when(values).set(anyString(),eq("done"),any(Duration.class));
        assertThrows(IllegalStateException.class,()->consumer.consume(EVENT));
        verify(mail).sendEmail(eq("buyer@example.com"),anyString(),anyString());
        verify(redis,never()).delete(anyString());
    }
}
