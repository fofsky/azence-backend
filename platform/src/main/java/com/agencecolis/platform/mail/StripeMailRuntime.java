package com.agencecolis.platform.mail;

/**
 * Drapeaux et garde-fous d'envoi des mails Stripe, exposés hors du module notification.
 */
public interface StripeMailRuntime {

    boolean stripeEmailsEnabled();

    boolean allowsCustomerFacingUrl(String url, String configKey);
}
