package com.notification_service.config;

import com.twilio.http.NetworkHttpClient;
import com.twilio.http.Request;
import com.twilio.http.Response;
import com.twilio.http.TwilioRestClient;
import org.apache.http.client.config.RequestConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TwilioConfig {
    @Bean
    TwilioRestClient twilioClient(@Value("${twilio.account.sid}") String sid,
                                  @Value("${twilio.auth.token}") String token,
                                  SmsTransport transport) {
        return new TwilioRestClient.Builder(sid, token).httpClient(transport).build();
    }

    @Bean
    SmsTransport smsTransport() {
        return new SmsTransport();
    }

    public static class SmsTransport extends NetworkHttpClient {
        public SmsTransport() {
            super(RequestConfig.copy(DEFAULT_REQUEST_CONFIG)
                    .setConnectTimeout(5000)
                    .setConnectionRequestTimeout(5000)
                    .setSocketTimeout(10000).build());
        }

        // Kafka owns retries. Avoid multiplying attempts inside the Twilio SDK.
        @Override
        public Response reliableRequest(Request request) {
            return makeRequest(request);
        }
    }
}
