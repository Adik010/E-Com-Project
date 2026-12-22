package com.notification_service.kafka;
import com.notification_service.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationConsumerTest {
    @Test void invalidEventsFailAndReplaySkipsCompletedEmail() {
        var mail=mock(EmailService.class);
        var sms=mock(SmsService.class);
        var redis=mock(StringRedisTemplate.class);
        ValueOperations<String,String> values=mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        String key="delivery:1:success:email";
        when(values.setIfAbsent(eq(key),eq("sending"),any(java.time.Duration.class))).thenReturn(true,false);
        when(values.get(key)).thenReturn("done");
        var consumer=new NotificationConsumer(mail,sms,redis,new tools.jackson.databind.ObjectMapper());
        assertThrows(IllegalArgumentException.class,()->consumer.consume("{}"));
        String event="""
            {"orderId":1,"email":"buyer@example.com","status":"success"}
            """;
        consumer.consume(event);
        consumer.consume(event);
        verify(mail,times(1)).sendEmail(eq("buyer@example.com"),anyString(),anyString());
        verifyNoInteractions(sms);
    }
}
