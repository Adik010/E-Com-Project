package com.payment_service;

import jakarta.persistence.*;
import com.payment_service.dto.OrderEvent;
import com.payment_service.kafka.OrderProducer;
import org.springframework.scheduling.annotation.*;

@Entity
class PaymentNotice {
    @Id Long orderId;
    String email;
    String status;
    boolean sent;
}

interface Notices extends org.springframework.data.jpa.repository.JpaRepository<PaymentNotice,Long> {
    java.util.List<PaymentNotice> findTop100BySentFalseOrderByOrderId();
}

@org.springframework.stereotype.Service
@EnableScheduling
@lombok.RequiredArgsConstructor
public class Delivery {
    private final Notices notices;
    private final OrderProducer producer;

    @org.springframework.transaction.annotation.Transactional
    public void enqueue(OrderEvent event) {
        if (notices.existsById(event.getOrderId())) return;
        var notice=new PaymentNotice();
        notice.orderId=event.getOrderId();
        notice.email=event.getEmail();
        notice.status=event.getStatus();
        notices.save(notice);
    }

    @Scheduled(fixedDelay=5000)
    public void publish() {
        for (var notice : notices.findTop100BySentFalseOrderByOrderId()) {
            producer.sendOrderEvent(new OrderEvent(notice.orderId,notice.email,null,notice.status));
            notice.sent=true;
            notices.save(notice);
        }
    }
}
