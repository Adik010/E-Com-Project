package com.payment_service;

import jakarta.persistence.*;
import com.payment_service.dto.OrderEvent;
import com.payment_service.kafka.OrderProducer;
import org.springframework.scheduling.annotation.*;

@Entity
class PaymentNotice {
    @Id Long orderId;
    String email;
    @Column(length=16) String mobile;
    String status;
    boolean sent;
}

interface Notices extends org.springframework.data.jpa.repository.JpaRepository<PaymentNotice,Long> {
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value="""
            INSERT INTO payment_notice(order_id,email,mobile,status,sent) VALUES (?1,?2,?3,?4,false)
            ON DUPLICATE KEY UPDATE order_id=order_id
            """,nativeQuery=true)
    void enqueueOnce(Long id,String email,String mobile,String status);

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
        notices.enqueueOnce(event.getOrderId(),event.getEmail(),event.getMobile(),event.getStatus());
    }

    @Scheduled(fixedDelay=5000)
    public void publish() {
        for (var notice : notices.findTop100BySentFalseOrderByOrderId()) {
            producer.sendOrderEvent(new OrderEvent(notice.orderId,notice.email,notice.mobile,notice.status));
            notice.sent=true;
            notices.save(notice);
        }
    }
}
