package com.agencecolis.provider.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.identity.ShipperNames;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.logistics.domain.ProviderReport;
import com.agencecolis.logistics.repo.ProviderReportRepository;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.repo.ProfileRepository;
import com.agencecolis.provider.web.dto.AdminProviderReportResponse;
import com.agencecolis.provider.web.dto.ProviderReportSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminProviderReportService {

    private final AdminAccess adminAccess;
    private final ProviderReportRepository providerReportRepository;
    private final ProfileRepository profileRepository;
    private final ShipperNames shipperNames;

    @Transactional(readOnly = true)
    public List<AdminProviderReportResponse> list(JwtPrincipal principal, UUID providerProfileId, int page, int size) {
        adminAccess.requireAny(principal, AdminPermission.AGENCIES_READ, AdminPermission.DISPUTES_READ);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Page<ProviderReport> rows = providerProfileId == null
                ? providerReportRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(Math.max(page, 0), safeSize))
                : providerReportRepository.findByProviderProfileIdOrderByCreatedAtDesc(
                providerProfileId,
                PageRequest.of(Math.max(page, 0), safeSize)
        );
        return mapRows(rows.getContent());
    }

    @Transactional(readOnly = true)
    public ProviderReportSummaryResponse summary(JwtPrincipal principal, UUID profileId) {
        adminAccess.requireAny(principal, AdminPermission.AGENCIES_READ, AdminPermission.DISPUTES_READ);
        profileRepository.findById(profileId).orElseThrow(() -> new NotFoundException("Provider profile not found."));
        Instant since = twelveMonthsAgo();
        long distinct12m = providerReportRepository.countDistinctReportersSince(profileId, since);
        long lifetime = providerReportRepository.countByProviderProfileId(profileId);
        Instant lastAt = providerReportRepository.findFirstByProviderProfileIdOrderByCreatedAtDesc(profileId)
                .map(ProviderReport::getCreatedAt)
                .orElse(null);
        List<AdminProviderReportResponse> recent = mapRows(
                providerReportRepository.findTop5ByProviderProfileIdOrderByCreatedAtDesc(profileId)
        );
        return new ProviderReportSummaryResponse(distinct12m, lifetime, lastAt, recent);
    }

    @Transactional(readOnly = true)
    public Map<UUID, Long> reportCounts12mByProfileId() {
        Instant since = twelveMonthsAgo();
        Map<UUID, Long> counts = new HashMap<>();
        for (Object[] row : providerReportRepository.countDistinctReportersByProfileSince(since)) {
            counts.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    private List<AdminProviderReportResponse> mapRows(List<ProviderReport> reports) {
        if (reports.isEmpty()) {
            return List.of();
        }
        List<UUID> profileIds = reports.stream().map(ProviderReport::getProviderProfileId).distinct().toList();
        List<UUID> shipperIds = reports.stream().map(ProviderReport::getReporterUserId).distinct().toList();
        Map<UUID, Profile> profiles = new HashMap<>();
        profileRepository.findAllById(profileIds).forEach(profile -> profiles.put(profile.getId(), profile));
        Map<UUID, String> shipperLabels = shipperNames.namesById(shipperIds);
        return reports.stream()
                .map(report -> {
                    Profile provider = profiles.get(report.getProviderProfileId());
                    String providerName = provider == null ? "" : provider.getDisplayName();
                    String reporter = shipperLabels.getOrDefault(report.getReporterUserId(), report.getReporterUserId().toString());
                    return new AdminProviderReportResponse(
                            report.getId(),
                            report.getProviderProfileId(),
                            providerName,
                            report.getReporterUserId(),
                            reporter,
                            report.getReasonCode(),
                            excerpt(report.getExplanation()),
                            report.getCreatedAt()
                    );
                })
                .toList();
    }

    private static Instant twelveMonthsAgo() {
        return Instant.now().atOffset(ZoneOffset.UTC).minusMonths(12).toInstant();
    }

    private static String excerpt(String text) {
        String value = text == null ? "" : text.trim();
        if (value.length() <= 160) {
            return value;
        }
        return value.substring(0, 157) + "…";
    }
}