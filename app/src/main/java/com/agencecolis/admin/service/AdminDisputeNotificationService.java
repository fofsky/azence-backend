package com.agencecolis.admin.service;

import com.agencecolis.admin.domain.Dispute;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.logistics.repo.ShipmentDisputeRepository;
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
    private final ProfileRepository profileRepository;
    private final ShipmentDisputeRepository shipmentDisputeRepository;
    private final ShipperPushPublisher shipperPushPublisher;

    public void notifyTakenCharge(Dispute dispute) {
        notifyBoth(
                dispute,
                "dispute-azence-review",
                "Litige pris en charge par AZENCE",
                """
                        Bonjour,

                        Le support AZENCE a pris en charge le litige « %s » (réf. %s).

                        Nous examinons le dossier entre vous et votre contrepartie. Vous recevrez un autre message lorsque la décision sera enregistrée.

                        — L’équipe AZENCE
                        """.formatted(dispute.getSubject(), reference(dispute.getId())));
        shipperPushPublisher.notify(
                dispute.getShipperId(),
                "Litige pris en charge",
                "AZENCE examine votre dossier.",
                disputePath(dispute)
        );
    }

    public void notifyClosed(Dispute dispute, String decision, String refundPayer, String motif) {
        String decisionLabel = decisionLabel(decision, refundPayer);
        String body = """
                Bonjour,

                Le litige « %s » (réf. %s) est clos.

                Décision : %s
                Motif : %s

                — L’équipe AZENCE
                """.formatted(dispute.getSubject(), reference(dispute.getId()), decisionLabel, motif.trim());
        notifyBoth(dispute, "dispute-azence-decision", "Décision sur votre litige", body);
        shipperPushPublisher.notify(
                dispute.getShipperId(),
                "Décision du litige",
                "AZENCE a enregistré une décision.",
                disputePath(dispute)
        );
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

    private void notifyBoth(Dispute dispute, String template, String subject, String body) {
        String shipperEmail = emailOfUser(dispute.getShipperId());
        String agencyEmail = emailOfProviderProfile(dispute.getProviderProfileId());
        if (!shipperEmail.isBlank()) {
            notificationService.sendDisputePartyNotice(shipperEmail, template, subject, body);
        }
        if (!agencyEmail.isBlank() && !agencyEmail.equalsIgnoreCase(shipperEmail)) {
            notificationService.sendDisputePartyNotice(agencyEmail, template, subject, body);
        }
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

    private String emailOfProviderProfile(UUID profileId) {
        if (profileId == null) {
            return "";
        }
        return profileRepository.findById(profileId)
                .map(Profile::getUserId)
                .map(this::emailOfUser)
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
                    ? "Remboursement du colis (à la charge de l’agence)"
                    : "azence".equalsIgnoreCase(refundPayer)
                            ? "Remboursement du colis (à la charge d’AZENCE)"
                            : "Remboursement du colis";
            case "suspend_agency" -> "Suspension du compte agence";
            case "suspend_shipper" -> "Suspension du compte expéditeur";
            default -> decision;
        };
    }
}