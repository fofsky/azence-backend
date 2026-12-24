package com.agencecolis.payments.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@ConfigurationProperties(prefix = "agence.payments")
public record PaymentsProperties(
        String successUrl,
        String cancelUrl,
        String portalReturnUrl,
        String connectRefreshUrl,
        String connectReturnUrl,
        List<String> connectTrustedOrigins,
        int platformFeeBps,
        String defaultCurrency,
        Map<String, PlanDefinition> plans
) {
    public PaymentsProperties {
        if (plans == null) {
            plans = Map.of();
        } else {
            Map<String, PlanDefinition> normalized = new LinkedHashMap<>();
            plans.forEach((key, value) -> normalized.put(key.toUpperCase(Locale.ROOT), value));
            plans = Map.copyOf(normalized);
        }
        connectTrustedOrigins = connectTrustedOrigins == null
                ? List.of()
                : connectTrustedOrigins.stream()
                .map(origin -> origin == null ? "" : origin.trim())
                .filter(origin -> !origin.isEmpty())
                .toList();
        if (defaultCurrency == null || defaultCurrency.isBlank()) {
            defaultCurrency = "USD";
        }
    }

    public PlanDefinition requirePlan(String plan) {
        if (plan == null || plan.isBlank()) {
            throw new IllegalArgumentException("Plan is required.");
        }
        PlanDefinition definition = plans.get(plan.trim().toUpperCase(Locale.ROOT));
        if (definition == null) {
            throw new IllegalArgumentException("Unknown plan: " + plan);
        }
        return definition;
    }

    public record PlanDefinition(
            String name,
            String priceId,
            long amountCents,
            String currency,
            String interval
    ) {
    }
}
