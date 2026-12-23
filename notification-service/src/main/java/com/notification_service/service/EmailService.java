package com.notification_service.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {
    private final JavaMailSender mail;
    private final String sender;

    public EmailService(JavaMailSender mail, @Value("${notification.mail.from}") String sender) {
        this.mail = mail;
        this.sender = sender;
    }

    public void sendEmail(String to, String subject, String text) {
        if (sender.isBlank()) throw new IllegalStateException("Email sender is not configured");
        var message = new SimpleMailMessage();
        message.setFrom(sender);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        mail.send(message);
    }
}
