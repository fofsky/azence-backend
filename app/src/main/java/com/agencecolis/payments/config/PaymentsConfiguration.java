package com.agencecolis.payments.config;

import com.stripe.StripeClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({PaymentsProperties.class, StripeModeProperties.class, AdminProperties.class})
public class PaymentsConfiguration {

    @Bean
    StripeProperties stripeProperties(StripeModeProperties mode) {
        return mode.activeCredentials();
    }

    @Bean
    StripeClient stripeClient(StripeProperties properties) {
        String key = StripeSecrets.normalize(properties.secretKey());
        if (key == null) {
            throw new IllegalStateException(
                    "Stripe secret key is missing. Configure STRIPE_ACTIVE_ENVIRONMENT and STRIPE_SECRET_KEY_TEST/LIVE in .env.");
        }
        return new StripeClient(key);
    }
}
