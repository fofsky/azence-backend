package com.agencecolis.notification.service;

import com.agencecolis.identity.repo.ShipperProfileRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.notification.config.NotifyProperties;
import com.agencecolis.notification.mail.AzenceEmailEvent;
import com.agencecolis.notification.mail.AzenceEmailLocale;
import com.agencecolis.notification.mail.AzenceEmailLocaleResolver;
import com.agencecolis.notification.mail.EmailVariableFormatter;
import com.agencecolis.notification.mail.MailDispatchGuard;
import com.agencecolis.notification.mail.TemplateEmailCommand;
import com.agencecolis.notification.mail.TemplateEmailDispatcher;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.messaging.IdentityEvents;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final TemplateEmailDispatcher templateEmailDispatcher;
    private final NotifyProperties notifyProperties;
    private final ShipperProfileRepository shipperProfileRepository;
    private final UserRepository userRepository;
    private final MailDispatchGuard mailDispatchGuard;

    @Value("${agence.identity.otp-ttl:PT10M}")
    private Duration otpTtl;

    @Transactional
    public void sendPasswordReset(IdentityEvents.PasswordResetRequested event) {
        AzenceEmailLocale locale = AzenceEmailLocaleResolver.resolvePreferredLanguage(null);
        String prenom = EmailVariableFormatter.greetingName(event.firstName(), locale);
        int dureeMinutes = (int) Math.max(1, otpTtl.toMinutes());
        String legacyBody = """
                Bonjour,

                Voici votre code de réinitialisation Agence Colis : %s

                Ce code expire bientôt. Si vous n'avez pas demandé cette réinitialisation, ignorez cet e-mail.
                """.formatted(event.code());
        TemplateEmailCommand command = TemplateEmailCommand.builder(AzenceEmailEvent.OTP, event.email())
                .locale(locale)
                .variable("prenom", prenom)
                .variable("code", event.code())
                .variable("duree_minutes", dureeMinutes)
                .tag("purpose", event.purpose())
                .idempotencyKey("otp:" + event.userId() + ":" + event.otpChallengeId())
                .legacy("Code de réinitialisation Agence Colis", legacyBody)
                .build();
        templateEmailDispatcher.dispatch(command);
        log.info("OTP email prepared purpose={} (Envoy subject may read as login code — validate copy with product)", event.purpose());
    }

    @Transactional
    public void sendAdminInvite(IdentityEvents.AdminInviteRequested event) {
        if (!notifyProperties.emailEnabled()) {
            log.info("Admin invite link for {}: {}", event.email(), event.link());
        }
        if (!mailDispatchGuard.allowsCustomerFacingUrl(event.link(), "ADMIN_PUBLIC_URL")) {
            return;
        }
        AzenceEmailLocale locale = AzenceEmailLocaleResolver.resolvePreferredLanguage(null);
        String prenom = EmailVariableFormatter.greetingName(event.firstName(), locale);
        int hours = (int) com.agencecolis.identity.service.AdminInviteService.TTL.toHours();
        String legacyBody = """
                Bonjour,

                Un compte administrateur Azence a été créé pour vous.
                Choisissez votre mot de passe avec ce lien. Il est valable 8 heures et ne sert qu'une fois :

                %s

                Si vous n'attendiez pas ce message, ignorez-le.
                """.formatted(event.link());
        TemplateEmailCommand command = TemplateEmailCommand.builder(AzenceEmailEvent.ADMIN_INVITE, event.email())
                .locale(locale)
                .variable("prenom", prenom)
                .variable("email", event.email())
                .variable("lien_activation", event.link())
                .variable("duree_heures", hours)
                .idempotencyKey("admin-invite:" + event.userId() + ":" + event.inviteId())
                .legacy("Activez votre compte administrateur Azence", legacyBody)
                .build();
        templateEmailDispatcher.dispatch(command);
    }

    @Transactional
    public void sendWelcome(IdentityEvents.UserRegistered event) {
        if (event.temporaryPassword() != null && !event.temporaryPassword().isBlank()) {
            sendTravelerWelcome(event);
            return;
        }
        AzenceEmailLocale locale = AzenceEmailLocaleResolver.resolvePreferredLanguage(null);
        String name = firstNonBlank(event.firstName(), event.commercialName(), "bonjour");
        String prenom = EmailVariableFormatter.greetingName(name, locale);
        String accountType = accountTypeLabel(event.role(), locale);
        String lien = loginUrl(event.role());
        String legacyBody = """
                Bonjour %s,

                Bienvenue sur Agence Colis. Votre compte %s est prêt.

                Vous pouvez dès maintenant vous connecter avec votre adresse e-mail.
                """.formatted(name, event.role() == null ? "utilisateur" : event.role().name().toLowerCase());
        TemplateEmailCommand command = TemplateEmailCommand.builder(AzenceEmailEvent.WELCOME, event.email())
                .locale(locale)
                .variable("prenom", prenom)
                .variable("email", event.email())
                .variable("lien", lien)
                .variable("type_compte", accountType)
                .tag("account_type", event.role() == null ? "unknown" : event.role().name().toLowerCase(Locale.ROOT))
                .idempotencyKey("welcome:" + event.userId() + ":" + accountTypeKey(event.role()))
                .legacy("Bienvenue sur Agence Colis", legacyBody)
                .build();
        templateEmailDispatcher.dispatch(command);
    }

    @Transactional
    public void sendTravelerWelcome(IdentityEvents.UserRegistered event) {
        AzenceEmailLocale locale = AzenceEmailLocaleResolver.resolvePreferredLanguage(null);
        String prenom = EmailVariableFormatter.greetingName(event.firstName(), locale);
        String agence = resolveAgencyName(event.agencyOwnerId(), event.commercialName());
        String identifiant = event.login() == null || event.login().isBlank() ? event.email() : event.login().trim();
        UUID credentialEventId = event.credentialEventId() == null ? event.userId() : event.credentialEventId();
        String legacyBody = """
                Bonjour %s,

                Bienvenue sur Agence Colis. Votre accès voyageur est prêt.

                Identifiant : %s
                Mot de passe : %s

                Vous pouvez vous connecter avec cet identifiant ou avec votre adresse e-mail %s.
                """.formatted(prenom, identifiant, event.temporaryPassword(), event.email());
        TemplateEmailCommand command = TemplateEmailCommand.builder(AzenceEmailEvent.TRAVELER_WELCOME, event.email())
                .locale(locale)
                .variable("prenom", prenom)
                .variable("agence", agence)
                .variable("email", identifiant)
                .variable("mot_de_passe_temporaire", event.temporaryPassword())
                .tag("agency_id", event.agencyOwnerId() == null ? "" : event.agencyOwnerId().toString())
                .idempotencyKey("traveler-welcome:" + event.userId() + ":" + credentialEventId)
                .legacy("Bienvenue sur Agence Colis", legacyBody)
                .build();
        templateEmailDispatcher.dispatch(command);
    }

    @Transactional
    public void sendParcelArrived(ParcelArrivedMailRequest request) {
        AzenceEmailLocale locale = AzenceEmailLocaleResolver.resolvePreferredLanguage(null);
        String prenom = resolveShipperFirstName(request.shipperUserId(), locale);
        String legacyBody = """
                Bonjour,

                Votre colis %s est arrivé à %s.

                Vous pouvez suivre la remise dans votre espace.
                """.formatted(request.referenceColis(), request.lieuArrivee());
        TemplateEmailCommand command = TemplateEmailCommand.builder(AzenceEmailEvent.PARCEL_ARRIVED, request.shipperEmail())
                .locale(locale)
                .variable("prenom", prenom)
                .variable("reference_colis", request.referenceColis())
                .variable("agence", request.agence())
                .variable("lieu_arrivee", request.lieuArrivee())
                .variable("date_arrivee", request.dateArrivee())
                .variable("trajet", request.trajet())
                .variable("lien", request.lien())
                .tag("shipment_id", request.shipmentId().toString())
                .tag("parcel_id", request.parcelId().toString())
                .idempotencyKey("parcel-arrived:" + request.shipmentId() + ":" + request.parcelId() + ":" + request.stepEventId())
                .legacy("Votre colis est arrivé", legacyBody)
                .build();
        templateEmailDispatcher.dispatch(command);
    }

    @Transactional
    public void sendDisputeReview(DisputeMailRequest request) {
        dispatchDispute(AzenceEmailEvent.DISPUTE_REVIEW, request);
    }

    @Transactional
    public void sendDisputeDecision(DisputeMailRequest request) {
        dispatchDispute(AzenceEmailEvent.DISPUTE_DECISION, request);
    }

    @Transactional
    public void sendAgencyReportWarning(AgencyReportWarningRequest request) {
        AzenceEmailLocale locale = AzenceEmailLocaleResolver.resolvePreferredLanguage(null);
        String prenom = EmailVariableFormatter.greetingName(request.contactName(), locale);
        String legacyBody = """
                Bonjour,

                Votre agence %s a reçu %d signalements distincts d'expéditeurs sur les 12 derniers mois.

                AZENCE examine ces signalements. Un nouveau seuil entraînera une suspension automatique du compte.

                — L'équipe AZENCE
                """.formatted(request.agencyName(), request.distinctReports()).trim();
        TemplateEmailCommand command = TemplateEmailCommand.builder(AzenceEmailEvent.AGENCY_REPORT_WARNING, request.recipientEmail())
                .locale(locale)
                .variable("prenom", prenom)
                .variable("agence", request.agencyName())
                .variable("nombre_signalements", request.distinctReports())
                .tag("agency_id", request.agencyId().toString())
                .idempotencyKey("agency-report-warning:" + request.agencyId() + ":" + request.thresholdCrossingId())
                .legacy("Avertissement — signalements expéditeurs", legacyBody)
                .build();
        templateEmailDispatcher.dispatch(command);
    }

    private void dispatchDispute(AzenceEmailEvent event, DisputeMailRequest request) {
        TemplateEmailCommand command = TemplateEmailCommand.builder(event, request.recipientEmail())
                .locale(request.locale())
                .variable("prenom", request.prenom())
                .variable("message_phase", request.messagePhase())
                .variable("reference_litige", request.referenceLitige())
                .variable("reference_colis", EmailVariableFormatter.textOrEmpty(request.referenceColis()))
                .variable("agence", request.agence())
                .variable("phase", request.phase())
                .variable("decision", EmailVariableFormatter.textOrEmpty(request.decision()))
                .variable("lien", request.lien())
                .tag("dispute_id", request.disputeId().toString())
                .tag("recipient_type", request.recipientType())
                .idempotencyKey(request.idempotencyKey())
                .legacy(request.legacySubject(), request.legacyBody())
                .build();
        templateEmailDispatcher.dispatch(command);
    }

    private String resolveAgencyName(UUID agencyOwnerId, String fallback) {
        if (agencyOwnerId != null) {
            return userRepository.findById(agencyOwnerId)
                    .map(user -> EmailVariableFormatter.textOrEmpty(user.getDisplayName()))
                    .filter(name -> !name.isBlank())
                    .orElse(EmailVariableFormatter.textOrEmpty(fallback));
        }
        return EmailVariableFormatter.textOrEmpty(fallback);
    }

    private String resolveShipperFirstName(UUID shipperUserId, AzenceEmailLocale locale) {
        return shipperProfileRepository.findById(shipperUserId)
                .map(profile -> EmailVariableFormatter.greetingName(profile.getFirstName(), locale))
                .orElseGet(() -> EmailVariableFormatter.greetingName(null, locale));
    }

    private String loginUrl(Role role) {
        String base = notifyProperties.appPublicUrl() == null ? "https://azence.io" : notifyProperties.appPublicUrl().trim();
        base = trimTrailingSlashes(base);
        if (role == Role.PROVIDER) {
            String dashboard = notifyProperties.agencyDashboardUrl();
            String url = dashboard == null || dashboard.isBlank() ? base + "/dashboard" : dashboard.trim();
            if (!mailDispatchGuard.allowsCustomerFacingUrl(url, "AGENCY_DASHBOARD_URL")) {
                return "";
            }
            return url;
        }
        if (!mailDispatchGuard.allowsCustomerFacingUrl(base, "APP_PUBLIC_URL")) {
            return "";
        }
        return base;
    }

    private static String trimTrailingSlashes(String base) {
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }

    private static String accountTypeLabel(Role role, AzenceEmailLocale locale) {
        if (role == null) {
            return locale == AzenceEmailLocale.EN ? "user" : "utilisateur";
        }
        return switch (role) {
            case SHIPPER -> locale == AzenceEmailLocale.EN ? "shipper" : "expéditeur";
            case PROVIDER -> locale == AzenceEmailLocale.EN ? "agency" : "agence";
            case TRAVELER -> locale == AzenceEmailLocale.EN ? "traveler" : "voyageur";
            case ADMIN -> locale == AzenceEmailLocale.EN ? "administrator" : "administrateur";
        };
    }

    private static String accountTypeKey(Role role) {
        return role == null ? "unknown" : role.name().toLowerCase(Locale.ROOT);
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

    public record ParcelArrivedMailRequest(
            UUID shipmentId,
            UUID parcelId,
            UUID stepEventId,
            UUID shipperUserId,
            String shipperEmail,
            String referenceColis,
            String agence,
            String lieuArrivee,
            String dateArrivee,
            String trajet,
            String lien
    ) {
    }

    public record DisputeMailRequest(
            UUID disputeId,
            String recipientEmail,
            String recipientType,
            AzenceEmailLocale locale,
            String prenom,
            String messagePhase,
            String referenceLitige,
            String referenceColis,
            String agence,
            String phase,
            String decision,
            String lien,
            String idempotencyKey,
            String legacySubject,
            String legacyBody
    ) {
    }

    public record AgencyReportWarningRequest(
            UUID agencyId,
            String recipientEmail,
            String agencyName,
            String contactName,
            long distinctReports,
            String thresholdCrossingId
    ) {
    }
}