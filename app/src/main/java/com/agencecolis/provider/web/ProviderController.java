package com.agencecolis.provider.web;

import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.security.SecuritySupport;
import com.agencecolis.logistics.service.ProviderReportService;
import com.agencecolis.logistics.web.dto.ProviderReportResponse;
import com.agencecolis.logistics.web.dto.ProviderReportStatusResponse;
import com.agencecolis.provider.service.AgencyAnalyticsService;
import com.agencecolis.provider.service.ProfileService;
import com.agencecolis.provider.service.VerificationService;
import com.agencecolis.provider.web.dto.AgencyAnalyticsResponse;
import com.agencecolis.provider.web.dto.AgencyAnalyticsResponse.ReviewItem;
import com.agencecolis.provider.web.dto.DocumentResponse;
import com.agencecolis.provider.web.dto.ProfileResponse;
import com.agencecolis.provider.web.dto.PublicCardResponse;
import com.agencecolis.provider.web.dto.PublicReviewsResponse;
import com.agencecolis.provider.web.dto.VerificationDecisionResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@RestController
@RequiredArgsConstructor
public class ProviderController {

    private final ProfileService profileService;
    private final VerificationService verificationService;
    private final AgencyAnalyticsService agencyAnalyticsService;
    private final ProviderReportService providerReportService;

    @GetMapping("/api/providers/me")
    ProfileResponse me() {
        return profileService.me(SecuritySupport.requireUser());
    }

    @PatchMapping("/api/providers/me")
    ProfileResponse update(@Valid @RequestBody UpdateProfileRequest request) {
        return profileService.update(
                SecuritySupport.requireUser(),
                request.displayName(),
                request.bio(),
                request.coverKey(),
                request.phone(),
                request.phonePublic(),
                request.dropOffPoints(),
                request.destinationCountries()
        );
    }

    @PostMapping("/api/providers/me/documents")
    DocumentResponse attachDocument(@Valid @RequestBody DocumentRequest request) {
        return profileService.attachDocument(
                SecuritySupport.requireUser(),
                request.objectKey(),
                request.purpose()
        );
    }

    @GetMapping("/api/providers/me/analytics")
    AgencyAnalyticsResponse analytics(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return agencyAnalyticsService.forAgency(SecuritySupport.requireUser(), from, to);
    }

    @GetMapping("/api/providers/{id}/public")
    PublicCardResponse publicCard(@PathVariable UUID id) {
        UUID viewerId = SecuritySupport.currentUser().map(principal -> principal.id()).orElse(null);
        return profileService.publicCard(id, viewerId);
    }

    @GetMapping("/api/providers/{id}/public/cover")
    ResponseEntity<byte[]> publicCover(@PathVariable UUID id) {
        return profileService.publicCoverImage(id)
                .map(payload -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(payload.contentType()))
                        .cacheControl(CacheControl.maxAge(15, TimeUnit.MINUTES).cachePublic())
                        .body(payload.bytes()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/api/providers/{id}/reviews")
    PublicReviewsResponse publicReviews(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit) {
        return agencyAnalyticsService.publicReviews(id, limit);
    }

    @GetMapping("/api/providers/{id}/reviews/me")
    ReviewItem myReview(@PathVariable UUID id) {
        return agencyAnalyticsService.shipperReview(SecuritySupport.requireUser(), id)
                .orElseThrow(() -> new NotFoundException("Review not found."));
    }

    @PostMapping("/api/providers/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    ReviewItem review(@PathVariable UUID id, @Valid @RequestBody CreateReviewRequest request) {
        return agencyAnalyticsService.submitReview(
                SecuritySupport.requireUser(),
                id,
                request.rating(),
                request.comment()
        );
    }

    @GetMapping("/api/providers/{id}/report-status")
    ProviderReportStatusResponse reportStatus(@PathVariable UUID id) {
        return providerReportService.status(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/providers/{id}/report")
    @ResponseStatus(HttpStatus.CREATED)
    ProviderReportResponse report(@PathVariable UUID id, @Valid @RequestBody ReportProviderRequest request) {
        return providerReportService.submit(
                SecuritySupport.requireUser(),
                id,
                request.reason(),
                request.explanation()
        );
    }

    @PostMapping("/api/verifications/{id}/decision")
    VerificationDecisionResponse decide(@PathVariable UUID id, @Valid @RequestBody DecisionRequest request) {
        return verificationService.decide(
                SecuritySupport.requireUser(),
                id,
                request.status(),
                request.rejectionReason()
        );
    }

    public record UpdateProfileRequest(
            @NotBlank @Size(max = 160) String displayName,
            @Size(max = 2000) String bio,
            String coverKey,
            @Size(max = 20) String phone,
            boolean phonePublic,
            List<@NotBlank @Size(max = 160) String> dropOffPoints,
            List<@Size(max = 80) String> destinationCountries
    ) {
    }

    public record DocumentRequest(@NotBlank String objectKey, @NotBlank String purpose) {
    }

    public record DecisionRequest(@NotBlank String status, @Size(max = 500) String rejectionReason) {
    }

    public record CreateReviewRequest(
            @Min(1) @Max(5) int rating,
            @Size(max = 500) String comment
    ) {
    }

    public record ReportProviderRequest(@NotBlank @Size(max = 64) String reason, @NotBlank String explanation) {
    }
}
