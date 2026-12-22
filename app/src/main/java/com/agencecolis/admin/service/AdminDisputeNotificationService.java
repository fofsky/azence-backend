package com.agencecolis.admin.service;

import com.agencecolis.admin.domain.Dispute;
import com.agencecolis.identity.domain.ShipperProfile;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.ShipperProfileRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.logistics.repo.ShipmentDisputeRepository;
import com.agencecolis.notification.config.NotifyProperties;
import com.agencecolis.notification.mail.AzenceEmailLocale;
import com.agencecolis.notification.mail.AzenceEmailLocaleResolver;
import com.agencecolis.notification.mail.EmailVariableFormatter;
import com.agencecolis.notification.push.ShipperPushPublisher;
import com.agencecolis.notification.service.NotificationService;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.repo.ProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminDisputeNotificationService {

    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final ShipperProfileRepository shipperProfileRepository;
    private final ProfileRepository profileRepository;
    private final ShipmentDisputeRepository shipmentDisputeRepository;
    private final ShipperPushPublisher shipperPushPublisher;
    private final NotifyProperties notifyProperties;

    public void notifyTakenCharge(Dispute dispute) {
        String legacyBody = """
                Bonjour,

                Le support AZENCE a pris en charge le litige « %s » (réf. %s).

                Nous examinons le dossier entre vous et votre contrepartie. Vous recevrez un autre message lorsque la décision sera enregistrée.

                — L'équipe AZENCE
                """.formatted(dispute.getSubject(), reference(dispute.getId()));
        notifyParties(
                dispute,
                "Litige pris en charge par AZENCE",
                reviewMessage(AzenceEmailLocale.FR),
                phaseReviewLabel(AzenceEmailLocale.FR),
                "",
                legacyBody,
                "dispute-review:" + dispute.getId() + ":%s:%s"
        );
        shipperPushPublisher.notify(
                dispute.getShipperId(),
                "Litige pris en charge",
                "AZENCE examine votre dossier.",
                disputePath(dispute)
        );
    }

    public void notifyClosed(Dispute dispute, String decision, String refundPayer, String motif, long decisionVersion) {
        String decisionLabel = decisionLabel(decision, refundPayer);
        String legacyBody = """
                Bonjour,

                Le litige « %s » (réf. %s) est clos.

                Décision : %s
                Motif : %s

                — L'équipe AZENCE
                """.formatted(dispute.getSubject(), reference(dispute.getId()), decisionLabel, motif.trim());
        String decisionText = decisionLabel + (motif == null || motif.isBlank() ? "" : " — " + motif.trim());
        notifyParties(
                dispute,
                "Décision sur votre litige",
                closedMessage(AzenceEmailLocale.FR),
                phaseDecisionLabel(AzenceEmailLocale.FR),
                decisionText,
                legacyBody,
                "dispute-decision:" + dispute.getId() + ":" + decisionVersion + ":%s:%s"
        );
        shipperPushPublisher.notify(
                dispute.getShipperId(),
                "Décision du litige",
                "AZENCE a enregistré une décision.",
                disputePath(dispute)
        );
    }

    private void notifyParties(
            Dispute dispute,
            String legacySubject,
            String messagePhaseFr,
            String phaseFr,
            String decisionFr,
            String legacyBody,
            String idempotencyPattern
    ) {
        Profile agencyProfile = profileRepository.findById(dispute.getProviderProfileId()).orElse(null);
        String agencyName = agencyProfile == null ? "" : agencyProfile.getDisplayName();
        UUID shipmentId = resolveShipmentId(dispute);
        String shipperEmail = emailOfUser(dispute.getShipperId());
        notifyRecipient(
                dispute,
                dispute.getShipperId(),
                "shipper",
                legacySubject,
                messagePhaseFr,
                phaseFr,
                decisionFr,
                legacyBody,
                idempotencyPattern,
                shipperLink(shipmentId)
        );
        if (agencyProfile != null) {
            String agencyEmail = emailOfUser(agencyProfile.getUserId());
            if (!agencyEmail.isBlank() && !agencyEmail.equalsIgnoreCase(shipperEmail)) {
                notifyRecipient(
                        dispute,
                        agencyProfile.getUserId(),
                        "agency",
                        legacySubject,
                        messagePhaseFr,
                        phaseFr,
                        decisionFr,
                        legacyBody,
                        idempotencyPattern,
                        agencyDisputesLink()
                );
            }
        }
    }

    private void notifyRecipient(
            Dispute dispute,
            UUID userId,
            String recipientType,
            String legacySubject,
            String messagePhaseFr,
            String phaseFr,
            String decisionFr,
            String legacyBody,
            String idempotencyPattern,
            String lien
    ) {
        String email = emailOfUser(userId);
        if (email.isBlank()) {
            return;
        }
        AzenceEmailLocale locale = AzenceEmailLocaleResolver.resolvePreferredLanguage(null);
        String prenom = prenomFor(userId, locale);
        Profile agencyProfile = profileRepository.findById(dispute.getProviderProfileId()).orElse(null);
        String agencyName = agencyProfile == null ? "" : agencyProfile.getDisplayName();
        NotificationService.DisputeMailRequest request = new NotificationService.DisputeMailRequest(
                dispute.getId(),
                email,
                recipientType,
                locale,
                prenom,
                messagePhaseFr,
                reference(dispute.getId()),
                EmailVariableFormatter.textOrEmpty(dispute.getTargetLabel()),
                agencyName,
                phaseFr,
                decisionFr,
                lien,
                idempotencyPattern.formatted(recipientType, userId),
                legacySubject,
                legacyBody
        );
        if (decisionFr.isBlank()) {
            notificationService.sendDisputeReview(request);
        } else {
            notificationService.sendDisputeDecision(request);
        }
    }

    private String shipperLink(UUID shipmentId) {
        if (shipmentId == null) {
            return "agence-colis://shipments";
        }
        return "agence-colis://shipment/" + shipmentId + "/dispute";
    }

    private String agencyDisputesLink() {
        String dashboard = notifyProperties.agencyDashboardUrl();
        if (dashboard == null || dashboard.isBlank()) {
            return "https://azence.io/dashboard/litiges";
        }
        String base = dashboard.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/litiges";
    }

    private UUID resolveShipmentId(Dispute dispute) {
        if (dispute.getShipmentDisputeId() == null) {
            return null;
        }
        return shipmentDisputeRepository.findById(dispute.getShipmentDisputeId())
                .map(row -> row.getShipmentId())
                .orElse(null);
    }

    private String prenomFor(UUID userId, AzenceEmailLocale locale) {
        return shipperProfileRepository.findById(userId)
                .map(ShipperProfile::getFirstName)
                .map(name -> EmailVariableFormatter.greetingName(name, locale))
                .orElseGet(() -> userRepository.findById(userId)
                        .map(User::getDisplayName)
                        .map(name -> EmailVariableFormatter.greetingName(name, locale))
                        .orElseGet(() -> EmailVariableFormatter.greetingName(null, locale)));
    }

    private String disputePath(Dispute dispute) {
        if (dispute.getShipmentDisputeId() != null) {
            return shipmentDisputeRepository.findById(dispute.getShipmentDisputeId())
                    .map(row -> "/shipment/" + row.getShipmentId() + "/dispute")
                    .orElseGet(() -> fallbackPath(dispute));
        }
        return fallbackPath(dispute);
    }

    private static String fallbackPath(Dispute dispute) {
        if (dispute.getContestedRequestId() != null) {
            return "/request/" + dispute.getContestedRequestId();
        }
        String target = dispute.getTargetPath();
        if (target != null && target.startsWith("/")) {
            return target;
        }
        return "/shipments";
    }

    private String emailOfUser(UUID userId) {
        if (userId == null) {
            return "";
        }
        return userRepository.findById(userId)
                .map(User::getEmail)
                .map(this::normalizeEmail)
                .orElse("");
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String reference(UUID id) {
        if (id == null) {
            return "";
        }
        String hex = id.toString().replace("-", "");
        return hex.length() <= 6 ? hex : hex.substring(0, 6);
    }

    private static String decisionLabel(String decision, String refundPayer) {
        if (decision == null) {
            return "—";
        }
        return switch (decision.trim().toLowerCase(Locale.ROOT)) {
            case "refund" -> "agency".equalsIgnoreCase(refundPayer)
                    ? "Remboursement du colis (à la charge de l'agence)"
                    : "azence".equalsIgnoreCase(refundPayer)
                            ? "Remboursement du colis (à la charge d'AZENCE)"
                            : "Remboursement du colis";
            case "suspend_agency" -> "Suspension du compte agence";
            case "suspend_shipper" -> "Suspension du compte expéditeur";
            default -> decision;
        };
    }

    private static String reviewMessage(AzenceEmailLocale locale) {
        return locale == AzenceEmailLocale.EN
                ? "AZENCE support has taken charge of your dispute."
                : "Le support AZENCE a pris en charge votre litige.";
    }

    private static String closedMessage(AzenceEmailLocale locale) {
        return locale == AzenceEmailLocale.EN
                ? "Your dispute has been closed."
                : "Votre litige est clos.";
    }

    private static String phaseReviewLabel(AzenceEmailLocale locale) {
        return locale == AzenceEmailLocale.EN ? "Under review" : "Prise en charge";
    }

    private static String phaseDecisionLabel(AzenceEmailLocale locale) {
        return locale == AzenceEmailLocale.EN ? "Decision recorded" : "Décision enregistrée";
    }
}