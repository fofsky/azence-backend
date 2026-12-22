package com.agencecolis.notification.mail;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnvoyErrorClassifierTest {

    @Test
    void classifiesRecipientRemovedFromBody() {
        EnvoyMailException.Kind kind = EnvoyErrorClassifier.kindForHttpError(
                422,
                "{\"error\":\"recipient suppressed\"}"
        );
        assertEquals(EnvoyMailException.Kind.RECIPIENT_REMOVED, kind);
    }

    @Test
    void classifiesConfiguration422WhenBodyIsNotRecipient() {
        EnvoyMailException.Kind kind = EnvoyErrorClassifier.kindForHttpError(
                422,
                "{\"error\":\"missing variable prenom\"}"
        );
        assertEquals(EnvoyMailException.Kind.CONFIGURATION, kind);
    }

    @Test
    void detectsRecipientRemovedHeuristics() {
        assertTrue(EnvoyErrorClassifier.isRecipientRemoved("Recipient has been deleted"));
        assertFalse(EnvoyErrorClassifier.isRecipientRemoved("template not published"));
    }
}