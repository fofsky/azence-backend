package com.agencecolis.notification.mail;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class TemplateEmailCommand {

    private final AzenceEmailEvent event;
    private final String recipient;
    private final AzenceEmailLocale locale;
    private final Map<String, Object> variables;
    private final Map<String, String> tags;
    private final String idempotencyKey;
    private final String legacySubject;
    private final String legacyBody;
    private final String replyTo;

    private TemplateEmailCommand(Builder builder) {
        this.event = Objects.requireNonNull(builder.event);
        this.recipient = normalizeEmail(builder.recipient);
        this.locale = builder.locale == null ? AzenceEmailLocale.FR : builder.locale;
        this.variables = Map.copyOf(builder.variables);
        this.tags = Map.copyOf(builder.tags);
        this.idempotencyKey = Objects.requireNonNull(builder.idempotencyKey, "idempotencyKey");
        this.legacySubject = builder.legacySubject;
        this.legacyBody = builder.legacyBody;
        this.replyTo = builder.replyTo;
    }

    public static Builder builder(AzenceEmailEvent event, String recipient) {
        return new Builder(event, recipient);
    }

    public AzenceEmailEvent event() {
        return event;
    }

    public String recipient() {
        return recipient;
    }

    public AzenceEmailLocale locale() {
        return locale;
    }

    public Map<String, Object> variables() {
        return variables;
    }

    public Map<String, String> tags() {
        return tags;
    }

    public String idempotencyKey() {
        return idempotencyKey;
    }

    public String legacySubject() {
        return legacySubject;
    }

    public String legacyBody() {
        return legacyBody;
    }

    public String replyTo() {
        return replyTo;
    }

    public Map<String, String> mergedTags() {
        Map<String, String> merged = new LinkedHashMap<>();
        merged.put("source", "azence-backend");
        merged.put("event", event.tagEvent());
        merged.put("locale", locale.tag());
        merged.putAll(tags);
        return Map.copyOf(merged);
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    public static final class Builder {
        private final AzenceEmailEvent event;
        private final String recipient;
        private AzenceEmailLocale locale = AzenceEmailLocale.FR;
        private final Map<String, Object> variables = new LinkedHashMap<>();
        private final Map<String, String> tags = new LinkedHashMap<>();
        private String idempotencyKey;
        private String legacySubject;
        private String legacyBody;
        private String replyTo;

        private Builder(AzenceEmailEvent event, String recipient) {
            this.event = event;
            this.recipient = recipient;
        }

        public Builder locale(AzenceEmailLocale locale) {
            this.locale = locale;
            return this;
        }

        public Builder variable(String name, Object value) {
            this.variables.put(name, value);
            return this;
        }

        public Builder variables(Map<String, Object> vars) {
            this.variables.putAll(vars);
            return this;
        }

        public Builder tag(String key, String value) {
            if (value != null && !value.isBlank()) {
                this.tags.put(key, value);
            }
            return this;
        }

        public Builder idempotencyKey(String key) {
            this.idempotencyKey = key;
            return this;
        }

        public Builder legacy(String subject, String body) {
            this.legacySubject = subject;
            this.legacyBody = body;
            return this;
        }

        public Builder replyTo(String replyTo) {
            this.replyTo = replyTo;
            return this;
        }

        public TemplateEmailCommand build() {
            return new TemplateEmailCommand(this);
        }
    }
}