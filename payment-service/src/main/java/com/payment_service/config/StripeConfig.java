package com.payment_service.config;

import com.stripe.StripeClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StripeConfig {
    @Bean
    StripeClient stripeClient(@Value("${stripe.secret.key}") String secretKey) {
        if (!secretKey.matches("(sk|rk)_(test|live)_.+"))
            throw new IllegalStateException("A Stripe server key is required");
        return StripeClient.builder().setApiKey(secretKey)
                .setConnectTimeout(2500).setReadTimeout(8000).setMaxNetworkRetries(1).build();
    }
}
