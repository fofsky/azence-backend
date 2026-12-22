package com.agencecolis.notification.service;

import com.agencecolis.notification.config.NotifyProperties;
import com.agencecolis.notification.domain.ContactLead;
import com.agencecolis.notification.mail.AzenceEmailEvent;
import com.agencecolis.notification.mail.AzenceEmailLocale;
import com.agencecolis.notification.mail.AzenceEmailLocaleResolver;
import com.agencecolis.notification.mail.EmailVariableFormatter;
import com.agencecolis.notification.mail.TemplateEmailCommand;
import com.agencecolis.notification.mail.TemplateEmailDispatcher;
import com.agencecolis.notification.repo.ContactLeadRepository;
import com.agencecolis.notification.web.dto.ContactRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ContactService {

    private final ContactLeadRepository contactLeadRepository;
    private final TemplateEmailDispatcher templateEmailDispatcher;
    private final NotifyProperties notifyProperties;

    @Transactional
    public void submit(ContactRequest request) {
        Instant now = Instant.now();
        UUID leadId = UUID.randomUUID();
        contactLeadRepository.save(new ContactLead(
                leadId,
                request.name().trim(),
                request.email().trim().toLowerCase(),
                request.subject().trim(),
                request.message().trim(),
                now
        ));

        String inbox = notifyProperties.contactInbox();
        AzenceEmailLocale locale = AzenceEmailLocaleResolver.contactInboxLocale();
        String legacyBody = """
                Nouveau message de contact Agence Colis

                Nom : %s
                E-mail : %s
                Sujet : %s

                %s
                """.formatted(
                request.name().trim(),
                request.email().trim(),
                request.subject().trim(),
                request.message().trim()
        );
        TemplateEmailCommand command = TemplateEmailCommand.builder(AzenceEmailEvent.CONTACT_NOTIFICATION, inbox)
                .locale(locale)
                .variable("nom", request.name().trim())
                .variable("email", request.email().trim())
                .variable("sujet", request.subject().trim())
                .variable("message", request.message().trim())
                .variable("date_envoi", EmailVariableFormatter.formatInstant(now, ZoneId.of("Europe/Paris"), locale))
                .tag("locale", locale.tag())
                .idempotencyKey("contact:" + leadId)
                .legacy("[Contact] " + request.subject().trim(), legacyBody)
                .replyTo(request.email().trim())
                .build();
        templateEmailDispatcher.dispatch(command);
    }
}