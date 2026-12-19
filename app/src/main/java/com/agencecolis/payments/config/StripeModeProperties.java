package com.agencecolis.payments.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "stripe")
public record StripeModeProperties(
        String activeEnvironment,
        Keys test,
        Keys live
) {

    public record Keys(String secretKey, String publishableKey, String webhookSecret) {
    }

    public String resolvedEnvironment() {
        return isLiveActive() ? "live" : "test";
    }

    public boolean isLiveActive() {
        return "live".equalsIgnoreCase(trim(activeEnvironment));
    }

    public StripeProperties activeCredentials() {
        Keys keys = isLiveActive() ? live : test;
        if (keys == null) {
            keys = new Keys(null, null, null);
        }
        String secret = StripeSecrets.normalize(keys.secretKey());
        if (secret == null) {
            String mode = resolvedEnvironment();
            throw new IllegalStateException(
                    "Stripe " + mode + " is active (STRIPE_ACTIVE_ENVIRONMENT) but STRIPE_SECRET_KEY_"
                            + mode.toUpperCase()
                            + " is missing or invalid in .env.");
        }
        if (isLiveActive()) {
            if (!secret.startsWith("sk_live_") && !secret.startsWith("rk_live_")) {
                throw new IllegalStateException(
                        "STRIPE_ACTIVE_ENVIRONMENT=live requires STRIPE_SECRET_KEY_LIVE (sk_live_…).");
            }
        }
        String publishable = keys != null
                ? StripeSecrets.normalizePublishable(keys.publishableKey())
                : null;
        String webhook = keys != null && keys.webhookSecret() != null ? keys.webhookSecret().trim() : "";
        return new StripeProperties(secret, webhook, publishable == null ? "" : publishable);
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}