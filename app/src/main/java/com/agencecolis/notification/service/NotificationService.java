package com.agencecolis.notification.service;

import com.agencecolis.notification.config.NotifyProperties;
import com.agencecolis.notification.domain.Delivery;
import com.agencecolis.notification.domain.DeliveryStatus;
import com.agencecolis.notification.mail.EmailSender;
import com.agencecolis.notification.repo.DeliveryRepository;
import com.agencecolis.platform.messaging.IdentityEvents;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final DeliveryRepository deliveryRepository;
    private final EmailSender emailSender;
    private final NotifyProperties notifyProperties;

    @Transactional
    public void sendPasswordReset(IdentityEvents.PasswordResetRequested event) {
        String recipient = normalizeEmail(event.email());
        String body = """
                Bonjour,

                Voici votre code de réinitialisation Agence Colis : %s

                Ce code expire bientôt. Si vous n'avez pas demandé cette réinitialisation, ignorez cet e-mail.
                """.formatted(event.code());
        dispatch(recipient, "password-reset-otp", "Code de réinitialisation Agence Colis", body);
    }

    @Transactional
    public void sendAdminInvite(IdentityEvents.AdminInviteRequested event) {
        String recipient = normalizeEmail(event.email());
        if (!notifyProperties.emailEnabled()) {
            log.info("Admin invite link for {}: {}", recipient, event.link());
        }
        String body = """
                Bonjour,

                Un compte administrateur Azence a été créé pour vous.
                Choisissez votre mot de passe avec ce lien. Il est valable 8 heures et ne sert qu'une fois :

                %s

                Si vous n'attendiez pas ce message, ignorez-le.
                """.formatted(event.link());
        dispatch(recipient, "admin-invite", "Activez votre compte administrateur Azence", body);
    }

    @Transactional
    public void sendWelcome(IdentityEvents.UserRegistered event) {
        String recipient = normalizeEmail(event.email());
        String name = firstNonBlank(event.firstName(), event.commercialName(), "bonjour");
        String body = travelerWelcome(event, name, recipient);
        if (body == null) {
            body = """
                    Bonjour %s,

                    Bienvenue sur Agence Colis. Votre compte %s est prêt.

                    Vous pouvez dès maintenant vous connecter avec votre adresse e-mail.
                    """.formatted(name, event.role() == null ? "utilisateur" : event.role().name().toLowerCase());
        }
        dispatch(recipient, "welcome", "Bienvenue sur Agence Colis", body);
    }

    @Transactional
    public void sendParcelArrived(String email, String trackingCode, String destination) {
        String place = destination == null || destination.isBlank() ? "destination" : destination.trim();
        String code = trackingCode == null ? "" : trackingCode.trim();
        String body = """
                Bonjour,

                Votre colis %s est arrivé à %s.

                Vous pouvez suivre la remise dans votre espace.
                """.formatted(code, place);
        dispatch(normalizeEmail(email), "parcel-arrived", "Votre colis est arrivé", body);
    }

    @Transactional
    public void sendDisputePartyNotice(String recipient, String template, String subject, String body) {
        dispatch(normalizeEmail(recipient), template, subject, body.trim());
    }

    private void dispatch(String recipient, String template, String subject, String body) {
        Delivery delivery = deliveryRepository.save(new Delivery(
                UUID.randomUUID(),
                template,
                recipient,
                DeliveryStatus.PENDING,
                Instant.now()
        ));
        if (!notifyProperties.emailEnabled()) {
            delivery.markSkipped();
            log.info("Email skipped (disabled) template={} to={}", template, recipient);
            return;
        }
        if (recipient.isBlank()) {
            delivery.markFailed();
            log.warn("Email aborted template={}: missing recipient", template);
            return;
        }
        try {
            emailSender.send(recipient, subject, body);
            delivery.markSent();
        } catch (RuntimeException ex) {
            delivery.markFailed();
            log.warn("Email failed template={} to={}: {}", template, recipient, ex.getMessage());
        }
    }

    private static String travelerWelcome(IdentityEvents.UserRegistered event, String name, String recipient) {
        if (event.login() == null || event.login().isBlank()
                || event.temporaryPassword() == null || event.temporaryPassword().isBlank()) {
            return null;
        }
        return """
                Bonjour %s,

                Bienvenue sur Agence Colis. Votre accès voyageur est prêt.

                Identifiant : %s
                Mot de passe : %s

                Vous pouvez vous connecter avec cet identifiant ou avec votre adresse e-mail %s.
                """.formatted(name, event.login().trim(), event.temporaryPassword(), recipient);
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return "";
    }
}
