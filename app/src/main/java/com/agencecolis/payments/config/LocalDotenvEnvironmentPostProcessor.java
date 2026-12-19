package com.agencecolis.payments.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads {@code .env} / {@code app/.env} when IntelliJ starts the process from the reactor root.
 * Loads Stripe keys from file when the process env has no complete secret for the active mode.
 */
public class LocalDotenvEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (stripeSecretReady(environment)) {
            return;
        }
        Path cwd = Path.of(System.getProperty("user.dir", "."));
        for (Path candidate : List.of(
                cwd.resolve(".env"),
                cwd.resolve("app").resolve(".env"),
                cwd.resolve("payments-service").resolve(".env")
        )) {
            Map<String, Object> values = read(candidate);
            if (!dotenvHasStripeSecret(values, environment)) {
                continue;
            }
            environment.getPropertySources().addFirst(new MapPropertySource("payments-dotenv", values));
            return;
        }
    }

    private static boolean stripeSecretReady(ConfigurableEnvironment environment) {
        String active = environment.getProperty("STRIPE_ACTIVE_ENVIRONMENT", "test");
        boolean live = "live".equalsIgnoreCase(active != null ? active.trim() : "test");
        if (live) {
            return StripeSecrets.normalize(environment.getProperty("STRIPE_SECRET_KEY_LIVE")) != null;
        }
        if (StripeSecrets.normalize(environment.getProperty("STRIPE_SECRET_KEY_TEST")) != null) {
            return true;
        }
        return StripeSecrets.normalize(environment.getProperty("STRIPE_SECRET_KEY")) != null;
    }

    private static boolean dotenvHasStripeSecret(Map<String, Object> values, ConfigurableEnvironment environment) {
        String active = environment.getProperty("STRIPE_ACTIVE_ENVIRONMENT");
        if (active == null) {
            active = (String) values.get("STRIPE_ACTIVE_ENVIRONMENT");
        }
        boolean live = "live".equalsIgnoreCase(active != null ? active.trim() : "test");
        if (live) {
            return StripeSecrets.normalize((String) values.get("STRIPE_SECRET_KEY_LIVE")) != null;
        }
        if (StripeSecrets.normalize((String) values.get("STRIPE_SECRET_KEY_TEST")) != null) {
            return true;
        }
        return StripeSecrets.normalize((String) values.get("STRIPE_SECRET_KEY")) != null;
    }

    private static Map<String, Object> read(Path path) {
        if (!Files.isRegularFile(path)) {
            return Map.of();
        }
        Map<String, Object> values = new LinkedHashMap<>();
        try {
            for (String line : Files.readAllLines(path)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int split = trimmed.indexOf('=');
                if (split <= 0) {
                    continue;
                }
                String name = trimmed.substring(0, split).trim();
                String value = trimmed.substring(split + 1).trim();
                if (value.length() >= 2
                        && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'")))) {
                    value = value.substring(1, value.length() - 1);
                }
                values.put(name, value);
            }
        } catch (IOException ex) {
            return Map.of();
        }
        return values;
    }
}
