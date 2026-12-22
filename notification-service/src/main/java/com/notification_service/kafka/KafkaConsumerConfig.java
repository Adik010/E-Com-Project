package com.notification_service.kafka;

import org.springframework.context.annotation.*;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.*;
import org.springframework.util.backoff.FixedBackOff;
import org.apache.kafka.common.TopicPartition;

@Configuration
public class KafkaConsumerConfig {
    @Bean
    DefaultErrorHandler errorHandler(KafkaTemplate<Object,Object> template) {
        var recoverer = new DeadLetterPublishingRecoverer(template,
            (record,ex)->new TopicPartition("order-events.DLT",-1));
        recoverer.setFailIfSendResultIsError(true);
        return new DefaultErrorHandler(recoverer,new FixedBackOff(1500L,3L));
    }
}
