package com.agencecolis.notification.mail;

import java.util.Locale;

/**
 * Distingue une 422 de configuration d'une 422 destinataire supprimé à partir du corps Envoy.
 */
public final class EnvoyErrorClassifier {

    private EnvoyErrorClassifier() {
    }

    public static EnvoyMailException.Kind kindForHttpError(int statusCode, String responseBody) {
        if (statusCode == 409) {
            return EnvoyMailException.Kind.IDEMPOTENCY_CONFLICT;
        }
        if (statusCode == 404 || statusCode == 400) {
            return EnvoyMailException.Kind.CONFIGURATION;
        }
        if (statusCode == 422) {
            return isRecipientRemoved(responseBody)
                    ? EnvoyMailException.Kind.RECIPIENT_REMOVED
                    : EnvoyMailException.Kind.CONFIGURATION;
        }
        if (statusCode >= 500) {
            return EnvoyMailException.Kind.SERVER;
        }
        return EnvoyMailException.Kind.OTHER;
    }

    static boolean isRecipientRemoved(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return false;
        }
        String body = responseBody.toLowerCase(Locale.ROOT);
        return body.contains("recipient")
                && (body.contains("removed")
                || body.contains("deleted")
                || body.contains("suppressed")
                || body.contains("unsubscribed")
                || body.contains("bounce"));
    }
}