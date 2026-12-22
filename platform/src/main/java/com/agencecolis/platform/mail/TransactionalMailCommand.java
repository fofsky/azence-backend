package com.agencecolis.platform.mail;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Commande minimale d'e-mail transactionnel. N'expose aucune entité interne
 * du module notification.
 */
public final class TransactionalMailCommand {

    private final String event;
    private final String recipient;
    private final MailLocale locale;
    private final Map<String, Object> variables;
    private final Map<String, String> tags;
    private final String idempotencyKey;
    private final String legacySubject;
    private final String legacyBody;
    private final String replyTo;

    private TransactionalMailCommand(Builder builder) {
        this.event = Objects.requireNonNull(builder.event, "event");
        this.recipient = builder.recipient == null ? "" : builder.recipient.trim().toLowerCase();
        this.locale = builder.locale == null ? MailLocale.FR : builder.locale;
        this.variables = Map.copyOf(builder.variables);
        this.tags = Map.copyOf(builder.tags);
        this.idempotencyKey = Objects.requireNonNull(builder.idempotencyKey, "idempotencyKey");
        this.legacySubject = builder.legacySubject;
        this.legacyBody = builder.legacyBody;
        this.replyTo = builder.replyTo;
    }

    public static Builder builder(String event, String recipient) {
        return new Builder(event, recipient);
    }

    public String event() {
        return event;
    }

    public String recipient() {
        return recipient;
    }

    public MailLocale locale() {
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

    public static final class Builder {
        private final String event;
        private final String recipient;
        private MailLocale locale = MailLocale.FR;
        private final Map<String, Object> variables = new LinkedHashMap<>();
        private final Map<String, String> tags = new LinkedHashMap<>();
        private String idempotencyKey;
        private String legacySubject;
        private String legacyBody;
        private String replyTo;

        private Builder(String event, String recipient) {
            this.event = event;
            this.recipient = recipient;
        }

        public Builder locale(MailLocale locale) {
            this.locale = locale;
            return this;
        }

        public Builder variable(String name, Object value) {
            this.variables.put(name, value);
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

        public TransactionalMailCommand build() {
            return new TransactionalMailCommand(this);
        }
    }
}
