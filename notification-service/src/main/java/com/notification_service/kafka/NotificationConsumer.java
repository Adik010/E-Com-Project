package com.notification_service.kafka;


import com.notification_service.dto.OrderEvent;
import com.notification_service.service.EmailService;
import com.notification_service.service.SmsService;
import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Setter
@Getter
@Service
public class NotificationConsumer {

    private final EmailService emailService;
    private final SmsService smsService;

    public NotificationConsumer(EmailService emailService, SmsService smsService) {
        this.emailService = emailService;
        this.smsService = smsService;
    }


    @KafkaListener(
            topics = "order-events",
            groupId = "notification-group"
    )
    public void consume(OrderEvent event) {

        System.out.println("Event Received : " + event.getEmail());
        if(event.getStatus().equals("success")) {
            emailService.sendEmail(event.getEmail(), "Transaction Completed", "Your order is placed successfully: "+event.getOrderId());
            smsService.sendSms(event.getMobile(),"Transaction Completed" );
        }else{
            emailService.sendEmail(event.getEmail(), "Transaction Incompleted", "Your order is failed: "+event.getOrderId());
            smsService.sendSms(event.getMobile(), "Transaction Incompleted");
        }
        String subject = "Order Status Update";

        String body =
                "Order ID : " + event.getOrderId() +
                        "\nStatus : " + event.getStatus();


    }

}
