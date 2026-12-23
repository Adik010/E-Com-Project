package com.notification_service.service;

import com.twilio.http.TwilioRestClient;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SmsService {
    private final String from;
    private final TwilioRestClient client;

    public SmsService(TwilioRestClient client, @Value("${twilio.phone.number}") String from) {
        this.client = client;
        this.from = from;
    }

    public String sendSms(String to, String body) {
        if (from.isBlank()) throw new IllegalStateException("SMS sender is not configured");
        var message = Message.creator(new PhoneNumber(to), new PhoneNumber(from), body).create(client);
        if (message.getSid() == null || message.getSid().isBlank() || message.getErrorCode() != null)
            throw new IllegalStateException("Twilio did not accept the SMS");
        return message.getSid();
    }
}
