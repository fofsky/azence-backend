package com.agencecolis.logistics.service;

import com.agencecolis.admin.service.AdminJournal;
import com.agencecolis.logistics.repo.ProviderReportRepository;
import com.agencecolis.logistics.repo.ProviderReportThresholdStateRepository;
import com.agencecolis.platform.error.ConflictException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.repo.ProfileRepository;
import com.agencecolis.provider.service.AdminProviderService;
import com.agencecolis.provider.service.ProviderReportNotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProviderReportServiceTest {

    @Mock
    private ProfileRepository profileRepository;
    @Mock
    private ProviderReportRepository providerReportRepository;
    @Mock
    private ProviderReportThresholdStateRepository thresholdStateRepository;
    @Mock
    private AdminJournal adminJournal;
    @Mock
    private ProviderReportNotificationService notificationService;
    @Mock
    private AdminProviderService adminProviderService;

    @InjectMocks
    private ProviderReportService service;

    @Test
    void rejectsSecondReportWithinTwelveMonths() {
        UUID providerUserId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        UUID shipperId = UUID.randomUUID();
        JwtPrincipal principal = new JwtPrincipal(shipperId, "shipper@test.com", Role.SHIPPER, null);
        Profile profile = new Profile(profileId, providerUserId, "AGENCY", "Agence Test");
        when(profileRepository.findByUserId(providerUserId)).thenReturn(Optional.of(profile));
        when(providerReportRepository.existsByProviderProfileIdAndReporterUserIdAndCreatedAtGreaterThanEqual(
                eq(profileId),
                eq(shipperId),
                any(Instant.class)
        )).thenReturn(true);
        assertThrows(
                ConflictException.class,
                () -> service.submit(principal, providerUserId, "fraud_suspected", "Explanation suffisante ici.")
        );
    }
}