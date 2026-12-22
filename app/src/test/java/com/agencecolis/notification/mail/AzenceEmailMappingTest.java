package com.agencecolis.notification.mail;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AzenceEmailMappingTest {

    @Test
    void otpIdempotencyUsesChallengeNotCode() {
        UUID user = UUID.randomUUID();
        UUID challenge = UUID.randomUUID();
        String key = "otp:" + user + ":" + challenge;
        TemplateEmailCommand command = TemplateEmailCommand.builder(AzenceEmailEvent.OTP, "a@b.com")
                .variable("prenom", "à vous")
                .variable("code", "123456")
                .variable("duree_minutes", 10)
                .idempotencyKey(key)
                .legacy("S", "B")
                .build();
        assertEquals(key, command.idempotencyKey());
        assertTrue(command.idempotencyKey().contains(challenge.toString()));
        assertTrue(command.variables().containsKey("duree_minutes"));
    }

    @Test
    void welcomeAndTravelerUseDistinctEvents() {
        assertEquals("welcome", AzenceEmailEvent.WELCOME.internalTemplate());
        assertEquals("welcome", AzenceEmailEvent.TRAVELER_WELCOME.internalTemplate());
        assertEquals("traveler_welcome", AzenceEmailEvent.TRAVELER_WELCOME.tagEvent());
    }

    @Test
    void disputeEventsShareSlugRegistrySlot() {
        var empty = EnvoyTemplateSlugsFixtures.empty();
        var slugs = new com.agencecolis.notification.config.EnvoyTemplateSlugs(
                empty.otp(), empty.otpEn(), empty.travelerWelcome(), empty.travelerWelcomeEn(),
                empty.agencyReportWarning(), empty.agencyReportWarningEn(),
                "azence-dispute-notification-fr", "azence-dispute-notification-en",
                empty.adminInvite(), empty.adminInviteEn(), empty.welcome(), empty.welcomeEn(),
                empty.parcelArrived(), empty.parcelArrivedEn(), empty.contactNotification(), empty.contactNotificationEn(),
                empty.paymentReceipt(), empty.paymentReceiptEn(), empty.paymentFailed(), empty.paymentFailedEn(),
                empty.invoiceDue(), empty.invoiceDueEn(), empty.subscriptionRenewal(), empty.subscriptionRenewalEn(),
                empty.cardExpiring(), empty.cardExpiringEn(), empty.subscriptionCanceled(), empty.subscriptionCanceledEn(),
                empty.refundIssued(), empty.refundIssuedEn(), empty.connectActionRequired(), empty.connectActionRequiredEn(),
                empty.payoutSent(), empty.payoutSentEn(), empty.payoutFailed(), empty.payoutFailedEn()
        );
        EnvoyTemplateRegistry registry = new EnvoyTemplateRegistry(slugs);
        assertEquals("azence-dispute-notification-fr", registry.slug(AzenceEmailEvent.DISPUTE_REVIEW, AzenceEmailLocale.FR));
        assertEquals("azence-dispute-notification-en", registry.slug(AzenceEmailEvent.DISPUTE_DECISION, AzenceEmailLocale.EN));
    }
}