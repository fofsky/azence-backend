package com.agencecolis.logistics.service;

import com.agencecolis.admin.service.AdminJournal;
import com.agencecolis.logistics.domain.ProviderReport;
import com.agencecolis.logistics.domain.ProviderReportThresholdState;
import com.agencecolis.logistics.repo.ProviderReportRepository;
import com.agencecolis.logistics.repo.ProviderReportThresholdStateRepository;
import com.agencecolis.logistics.web.dto.ProviderReportResponse;
import com.agencecolis.logistics.web.dto.ProviderReportStatusResponse;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ConflictException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.identity.ProviderDirectory;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.repo.ProfileRepository;
import com.agencecolis.provider.service.AdminProviderService;
import com.agencecolis.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProviderReportService {

    private static final int WINDOW_MONTHS = 12;
    private static final int WARNING_THRESHOLD = 3;
    private static final int SUSPEND_THRESHOLD = 5;
    private static final int EXPLANATION_MIN = 10;
    private static final int EXPLANATION_MAX = 2000;
    private static final String AUTO_SUSPEND_REASON =
            "Suspension automatique : 5 signalements expéditeurs distincts sur 12 mois.";

    private final ProfileRepository profileRepository;
    private final ProviderReportRepository providerReportRepository;
    private final ProviderReportThresholdStateRepository thresholdStateRepository;
    private final AdminJournal adminJournal;
    private final NotificationService notificationService;
    private final AdminProviderService adminProviderService;
    private final ProviderDirectory providerDirectory;

    @Transactional(readOnly = true)
    public ProviderReportStatusResponse status(JwtPrincipal principal, UUID providerUserId) {
        requireShipper(principal);
        Profile profile = requireProviderProfile(providerUserId);
        Instant since = windowStart();
        boolean recent = providerReportRepository.existsByProviderProfileIdAndReporterUserIdAndCreatedAtGreaterThanEqual(
                profile.getId(),
                principal.id(),
                since
        );
        if (!recent) {
            return new ProviderReportStatusResponse(true, null);
        }
        Instant next = providerReportRepository
                .findFirstByProviderProfileIdAndReporterUserIdOrderByCreatedAtDesc(profile.getId(), principal.id())
                .map(row -> row.getCreatedAt().atOffset(ZoneOffset.UTC).plusMonths(WINDOW_MONTHS).toInstant())
                .orElse(null);
        return new ProviderReportStatusResponse(false, next);
    }

    @Transactional
    public ProviderReportResponse submit(JwtPrincipal principal, UUID providerUserId, String reasonCode, String explanation) {
        requireShipper(principal);
        if (principal.id().equals(providerUserId)) {
            throw new BadRequestException("You cannot report your own profile.");
        }
        Profile profile = requireProviderProfile(providerUserId);
        Instant since = windowStart();
        if (providerReportRepository.existsByProviderProfileIdAndReporterUserIdAndCreatedAtGreaterThanEqual(
                profile.getId(),
                principal.id(),
                since
        )) {
            throw new ConflictException("You already reported this agency in the last 12 months.");
        }
        String code = ProviderReportReason.normalize(reasonCode);
        String text = cleanExplanation(explanation);
        if ("other".equals(code) && text.isBlank()) {
            throw new BadRequestException("Explanation is required for reason other.");
        }
        Instant now = Instant.now();
        UUID reportId = UUID.randomUUID();
        providerReportRepository.save(new ProviderReport(
                reportId,
                profile.getId(),
                principal.id(),
                code,
                text,
                now
        ));
        adminJournal.recordSystem(
                "provider_reported",
                profile.getDisplayName(),
                "/providers/" + profile.getId()
        );
        applyThresholds(profile, now);
        return new ProviderReportResponse(reportId, "submitted");
    }

    private void applyThresholds(Profile profile, Instant now) {
        Instant since = windowStart(now);
        long distinct = providerReportRepository.countDistinctReportersSince(profile.getId(), since);
        ProviderReportThresholdState state = thresholdStateRepository.findById(profile.getId())
                .orElseGet(() -> thresholdStateRepository.save(new ProviderReportThresholdState(profile.getId())));
        if (distinct < WARNING_THRESHOLD) {
            state.clearWarningSent();
            thresholdStateRepository.save(state);
        } else if (distinct == WARNING_THRESHOLD && state.getWarningSentAt() == null) {
            notificationService.sendAgencyReportWarning(new NotificationService.AgencyReportWarningRequest(
                    profile.getUserId(),
                    providerEmail(profile),
                    profile.getDisplayName(),
                    profile.getDisplayName(),
                    distinct,
                    profile.getId() + "-threshold-" + WARNING_THRESHOLD
            ));
            state.markWarningSent(now);
            thresholdStateRepository.save(state);
        }
        if (distinct >= SUSPEND_THRESHOLD && !profile.isSuspended()) {
            adminProviderService.autoSuspendForProviderReports(profile.getId(), AUTO_SUSPEND_REASON);
            state.markAutoSuspended(now);
            thresholdStateRepository.save(state);
        }
    }

    private String providerEmail(Profile profile) {
        var account = providerDirectory.byUserId().get(profile.getUserId());
        return account == null || account.email() == null ? "" : account.email().trim();
    }

    private Profile requireProviderProfile(UUID providerUserId) {
        return profileRepository.findByUserId(providerUserId)
                .orElseThrow(() -> new NotFoundException("Provider not found."));
    }

    private static Instant windowStart() {
        return windowStart(Instant.now());
    }

    private static Instant windowStart(Instant now) {
        return now.atOffset(ZoneOffset.UTC).minusMonths(WINDOW_MONTHS).toInstant();
    }

    private static void requireShipper(JwtPrincipal principal) {
        if (principal.role() != Role.SHIPPER) {
            throw new ForbiddenException("Shipper role required.");
        }
    }

    private static String cleanExplanation(String explanation) {
        String text = explanation == null ? "" : explanation.trim();
        if (text.length() < EXPLANATION_MIN || text.length() > EXPLANATION_MAX) {
            throw new BadRequestException("Explanation must be between " + EXPLANATION_MIN + " and " + EXPLANATION_MAX + " characters.");
        }
        return text;
    }
}