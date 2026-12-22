package com.agencecolis.payments.service;

import com.agencecolis.platform.mail.StripeMailRuntime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scan mensuel des cartes qui expirent — exécuté uniquement si les mails Stripe Envoy sont activés.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CardExpiringEmailJob {

    private final StripeMailRuntime stripeMailRuntime;
    private final StripeCardExpiringScanner scanner;

    @Scheduled(cron = "0 0 8 1 * *")
    public void scanExpiringCards() {
        if (!stripeMailRuntime.stripeEmailsEnabled()) {
            return;
        }
        int sent = scanner.scanAndNotify();
        log.info("Card expiring scan completed, notifications dispatched={}", sent);
    }
}
