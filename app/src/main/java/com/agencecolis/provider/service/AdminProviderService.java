package com.agencecolis.provider.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.admin.service.AdminJournal;
import com.agencecolis.identity.AccountAccess;
import com.agencecolis.identity.service.MoneyStepUpService;
import com.agencecolis.identity.ProviderDirectory;
import com.agencecolis.identity.ProviderDirectory.Account;
import com.agencecolis.payments.ProviderBilling;
import com.agencecolis.payments.ProviderBilling.Period;
import com.agencecolis.payments.ProviderBilling.State;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.domain.VerificationCase;
import com.agencecolis.provider.repo.ProfileRepository;
import com.agencecolis.provider.repo.VerificationCaseRepository;
import com.agencecolis.payments.service.StripePaymentCardService;
import com.agencecolis.payments.web.dto.PaymentCardResponse;
import com.agencecolis.provider.web.dto.AdminProviderResponse;
import com.agencecolis.provider.web.dto.AdminProviderResponse.Agency;
import com.agencecolis.provider.web.dto.AdminProviderResponse.Representative;
import com.agencecolis.provider.web.dto.AdminProviderResponse.SubscriptionEntry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminProviderService {

    private static final Map<String, String> COUNTRIES = Map.ofEntries(
            Map.entry("US", "États-Unis"),
            Map.entry("SN", "Sénégal"),
            Map.entry("ML", "Mali"),
            Map.entry("GN", "Guinée"),
            Map.entry("CI", "Côte d’Ivoire"),
            Map.entry("GH", "Ghana"),
            Map.entry("NG", "Nigeria"),
            Map.entry("MA", "Maroc"),
            Map.entry("FR", "France"),
            Map.entry("CA", "Canada")
    );

    private final ProfileRepository profileRepository;
    private final VerificationCaseRepository verificationCaseRepository;
    private final ProviderDirectory providerDirectory;
    private final ProviderBilling providerBilling;
    private final AccountAccess accountAccess;
    private final AdminJournal adminJournal;
    private final MoneyStepUpService moneyStepUpService;
    private final AdminAccess adminAccess;
    private final AdminProviderReportService adminProviderReportService;

    @Transactional(readOnly = true)
    public List<AdminProviderResponse> list(JwtPrincipal principal) {
        adminAccess.requireAny(principal, AdminPermission.AGENCIES_READ, AdminPermission.REVENUES_SUBSCRIPTIONS_READ);
        return assemble(profileRepository.findAll());
    }

    @Transactional(readOnly = true)
    public AdminProviderResponse get(JwtPrincipal principal, UUID profileId) {
        adminAccess.require(principal, AdminPermission.AGENCIES_READ);
        return present(profileId);
    }

    @Transactional
    public AdminProviderResponse decide(
            JwtPrincipal principal,
            UUID profileId,
            String status,
            String rejectionReason
    ) {
        adminAccess.require(principal, AdminPermission.AGENCIES_UPDATE);
        String normalized = status == null ? "" : status.trim().toLowerCase(Locale.ROOT);
        if (!"approved".equals(normalized) && !"rejected".equals(normalized)) {
            throw new BadRequestException("Status must be approved or rejected.");
        }
        if ("rejected".equals(normalized)) {
            if (rejectionReason == null || rejectionReason.isBlank()) {
                throw new BadRequestException("Rejection reason is required.");
            }
        }
        Profile profile = requireProfile(profileId);
        String reason = "rejected".equals(normalized) ? rejectionReason.trim() : null;
        List<VerificationCase> cases = verificationCaseRepository.findByProfileId(profile.getId());
        VerificationCase verificationCase = cases.stream()
                .filter(item -> "pending".equalsIgnoreCase(item.getStatus()))
                .findFirst()
                .orElseGet(() -> cases.isEmpty()
                        ? verificationCaseRepository.save(new VerificationCase(UUID.randomUUID(), profile.getId()))
                        : cases.getFirst());
        verificationCase.decide(normalized, reason);
        for (VerificationCase other : cases) {
            if (other != verificationCase) {
                other.decide(normalized, reason);
            }
        }
        profile.updateVerificationStatus("approved".equals(normalized) ? "verified" : "rejected");
        adminJournal.record(
                principal,
                normalized,
                profile.getDisplayName(),
                "/providers/" + profile.getId()
        );
        return present(profileId);
    }

    @Transactional
    public AdminProviderResponse setSuspended(
            JwtPrincipal principal,
            UUID profileId,
            boolean suspended,
            String reason
    ) {
        adminAccess.require(principal, AdminPermission.AGENCIES_UPDATE);
        return applySuspension(principal, profileId, suspended, reason);
    }

    @Transactional
    public AdminProviderResponse applySuspension(
            JwtPrincipal principal,
            UUID profileId,
            boolean suspended,
            String reason
    ) {
        Profile profile = requireProfile(profileId);
        if (suspended) {
            if (reason == null || reason.isBlank()) {
                throw new BadRequestException("Suspension reason is required.");
            }
            profile.suspend(reason);
        } else {
            profile.reactivate();
        }
        accountAccess.apply(profile.getUserId(), suspended ? "suspended" : "active");
        if (suspended) {
            adminJournal.record(
                    principal,
                    "suspended",
                    profile.getDisplayName(),
                    "/providers/" + profile.getId()
            );
        }
        return present(profileId);
    }

    @Transactional
    public void autoSuspendForProviderReports(UUID profileId, String reason) {
        Profile profile = requireProfile(profileId);
        if (profile.isSuspended()) {
            return;
        }
        if (reason == null || reason.isBlank()) {
            throw new BadRequestException("Suspension reason is required.");
        }
        profile.suspend(reason.trim());
        accountAccess.apply(profile.getUserId(), "suspended");
        adminJournal.recordSystem(
                "provider_auto_suspended_reports",
                profile.getDisplayName(),
                "/providers/" + profile.getId()
        );
    }

    @Transactional
    public AdminProviderResponse grant(
            JwtPrincipal principal,
            UUID profileId,
            String plan,
            LocalDate startedOn,
            LocalDate endedOn
    ) {
        adminAccess.requireAny(principal, AdminPermission.AGENCIES_UPDATE, AdminPermission.REVENUES_SUBSCRIPTIONS_UPDATE);
        moneyStepUpService.require(principal);
        Profile profile = requireProfile(profileId);
        providerBilling.grant(profile.getUserId(), plan, startedOn, endedOn);
        return present(profileId);
    }

    @Transactional(readOnly = true)
    public PaymentCardResponse subscriptionPaymentCard(JwtPrincipal principal, UUID profileId, UUID subscriptionId) {
        adminAccess.requireAny(principal, AdminPermission.AGENCIES_READ, AdminPermission.REVENUES_SUBSCRIPTIONS_READ);
        Profile profile = requireProfile(profileId);
        return providerBilling.subscriptionPaymentCard(profile.getUserId(), subscriptionId)
                .map(card -> new PaymentCardResponse(card.brand(), card.last4()))
                .orElse(new PaymentCardResponse(null, null));
    }

    @Transactional
    public AdminProviderResponse refund(JwtPrincipal principal, UUID profileId, UUID subscriptionId) {
        adminAccess.requireAny(principal, AdminPermission.AGENCIES_UPDATE, AdminPermission.REVENUES_SUBSCRIPTIONS_UPDATE);
        moneyStepUpService.require(principal);
        Profile profile = requireProfile(profileId);
        providerBilling.refundStripeSubscription(profile.getUserId(), subscriptionId);
        return present(profileId);
    }

    @Transactional
    public AdminProviderResponse cancelGrants(JwtPrincipal principal, UUID profileId, List<UUID> ids) {
        adminAccess.requireAny(principal, AdminPermission.AGENCIES_UPDATE, AdminPermission.REVENUES_SUBSCRIPTIONS_UPDATE);
        moneyStepUpService.require(principal);
        Profile profile = requireProfile(profileId);
        providerBilling.cancelGrants(profile.getUserId(), ids);
        return present(profileId);
    }

    private AdminProviderResponse present(UUID profileId) {
        return assemble(List.of(requireProfile(profileId))).getFirst();
    }

    private List<AdminProviderResponse> assemble(List<Profile> profiles) {
        Map<UUID, Account> accounts = providerDirectory.byUserId();
        Map<UUID, State> billing = providerBilling.states(profiles.stream().map(Profile::getUserId).toList());
        Map<UUID, Long> reportCounts = adminProviderReportService.reportCounts12mByProfileId();
        Map<UUID, String> rejections = new HashMap<>();
        for (VerificationCase verificationCase : verificationCaseRepository.findAll()) {
            if (!"rejected".equalsIgnoreCase(verificationCase.getStatus())) {
                continue;
            }
            String reason = verificationCase.getRejectionReason();
            if (reason == null || reason.isBlank() || rejections.containsKey(verificationCase.getProfileId())) {
                continue;
            }
            rejections.put(verificationCase.getProfileId(), reason);
        }
        List<AdminProviderResponse> rows = new ArrayList<>();
        for (Profile profile : profiles) {
            rows.add(toResponse(
                    profile,
                    accounts.get(profile.getUserId()),
                    billing.get(profile.getUserId()),
                    rejections.get(profile.getId()),
                    reportCounts.getOrDefault(profile.getId(), 0L)
            ));
        }
        rows.sort(Comparator.comparing(AdminProviderResponse::displayName, String.CASE_INSENSITIVE_ORDER));
        return rows;
    }

    private AdminProviderResponse toResponse(
            Profile profile,
            Account account,
            State billing,
            String rejectionReason,
            long reportCount12m
    ) {
        boolean traveler = isTraveler(profile.getKind());
        String email = account == null || account.email() == null ? "" : account.email();
        String phone = firstNonBlank(profile.getPhone(), account == null ? null : account.phone());
        String fullName = firstNonBlank(account == null ? null : account.fullName(), profile.getDisplayName());
        List<String> destinationCountries;
        if (traveler) {
            String single = account == null || account.destinationCountry() == null
                    ? ""
                    : account.destinationCountry().trim();
            destinationCountries = single.isBlank() ? List.of() : List.of(single);
        } else {
            destinationCountries = profile.getDestinationCountries() == null
                    ? List.of()
                    : List.copyOf(profile.getDestinationCountries());
        }
        String destination = destinationCountries.isEmpty()
                ? ""
                : String.join(" · ", destinationCountries);
        String address = profile.getDropOffPoints() == null ? "" : String.join(", ", profile.getDropOffPoints());
        State state = billing == null ? new State("inactive", "none", List.of()) : billing;
        String verification = verificationStatus(profile.getVerificationStatus());
        return new AdminProviderResponse(
                profile.getId(),
                profile.getDisplayName(),
                traveler ? "traveler" : "agency",
                countryName(account == null ? null : account.phoneCountryIso()),
                "",
                destination,
                destinationCountries,
                email,
                phone,
                new Agency(profile.getDisplayName(), address),
                new Representative(fullName, traveler ? "Voyageur pro" : "Agence", email, phone),
                verification,
                "rejected".equals(verification) ? rejectionReason : null,
                state.subscriptionStatus(),
                state.history().stream().map(AdminProviderService::toEntry).toList(),
                state.connectStatus(),
                profile.isSuspended(),
                profile.getSuspensionReason(),
                reportCount12m
        );
    }

    private static SubscriptionEntry toEntry(Period period) {
        return new SubscriptionEntry(
                period.id(),
                period.startedOn(),
                period.endedOn(),
                period.status(),
                period.plan(),
                BigDecimal.valueOf(period.amountCents()).movePointLeft(2).setScale(2, RoundingMode.HALF_UP),
                period.refunded(),
                period.source(),
                period.paidThroughStripe()
        );
    }

    private Profile requireProfile(UUID profileId) {
        return profileRepository.findById(profileId)
                .orElseThrow(() -> new NotFoundException("Provider profile not found."));
    }

    private static boolean isTraveler(String kind) {
        return kind != null && kind.equalsIgnoreCase("TRAVELER");
    }

    private static String verificationStatus(String raw) {
        if (raw == null) {
            return "draft";
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "verified", "approved" -> "approved";
            case "pending", "review" -> "review";
            case "rejected" -> "rejected";
            default -> "draft";
        };
    }

    private static String countryName(String iso) {
        if (iso == null || iso.isBlank()) {
            return "";
        }
        String code = iso.trim().toUpperCase(Locale.ROOT);
        return COUNTRIES.getOrDefault(code, code);
    }

    private static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first.trim();
        }
        if (second != null && !second.isBlank()) {
            return second.trim();
        }
        return "";
    }
}
