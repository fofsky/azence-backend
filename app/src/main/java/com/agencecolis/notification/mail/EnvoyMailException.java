package com.agencecolis.notification.mail;

public class EnvoyMailException extends RuntimeException {

    private final int statusCode;
    private final Kind kind;

    public EnvoyMailException(int statusCode, Kind kind, String message) {
        super(message);
        this.statusCode = statusCode;
        this.kind = kind;
    }

    public int statusCode() {
        return statusCode;
    }

    public Kind kind() {
        return kind;
    }

    public enum Kind {
        CONFIGURATION,
        IDEMPOTENCY_CONFLICT,
        RECIPIENT_REMOVED,
        SERVER,
        OTHER
    }

    public static Kind classify(int statusCode) {
        return switch (statusCode) {
            case 404, 400 -> Kind.CONFIGURATION;
            case 409 -> Kind.IDEMPOTENCY_CONFLICT;
            case 422 -> Kind.RECIPIENT_REMOVED;
            default -> statusCode >= 500 ? Kind.SERVER : Kind.OTHER;
        };
    }
}