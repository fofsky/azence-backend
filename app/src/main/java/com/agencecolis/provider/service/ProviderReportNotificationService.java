package com.agencecolis.provider.service;

import com.agencecolis.identity.ProviderDirectory;
import com.agencecolis.notification.mail.EmailSender;
import com.agencecolis.provider.domain.Profile;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProviderReportNotificationService {

    private static final String SUBJECT = "Avertissement — signalements expéditeurs";

    private final EmailSender emailSender;
    private final ProviderDirectory providerDirectory;

    public void sendWarningIfPossible(Profile profile, long distinctCount12m) {
        var account = providerDirectory.byUserId().get(profile.getUserId());
        String email = account == null || account.email() == null ? "" : account.email();
        if (email == null || email.isBlank()) {
            log.warn("Provider report warning skipped: no email for profile {}", profile.getId());
            return;
        }
        String body = """
                Bonjour,

                Votre agence %s a reçu %d signalements distincts d’expéditeurs sur les 12 derniers mois.

                AZENCE examine ces signalements. Un nouveau seuil entraînera une suspension automatique du compte.

                — L’équipe AZENCE
                """.formatted(profile.getDisplayName(), distinctCount12m).trim();
        try {
            emailSender.send(email.trim(), SUBJECT, body);
        } catch (IllegalStateException ex) {
            log.warn("Provider report warning not sent (mail not configured): {}", ex.getMessage());
        }
    }
}