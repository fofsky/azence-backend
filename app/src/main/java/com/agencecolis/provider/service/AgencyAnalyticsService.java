package com.agencecolis.provider.service;

import com.agencecolis.identity.ShipperNames;
import com.agencecolis.logistics.AgencyActivity;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.domain.AgencyReview;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.repo.AgencyReviewRepository;
import com.agencecolis.provider.repo.ProfileRepository;
import com.agencecolis.provider.repo.ShopViewRepository;
import com.agencecolis.provider.web.dto.AgencyAnalyticsResponse;
import com.agencecolis.provider.web.dto.AgencyAnalyticsResponse.Metric;
import com.agencecolis.provider.web.dto.AgencyAnalyticsResponse.ParcelMetric;
import com.agencecolis.provider.web.dto.AgencyAnalyticsResponse.RequestMetric;
import com.agencecolis.provider.web.dto.AgencyAnalyticsResponse.ReviewItem;
import com.agencecolis.provider.web.dto.AgencyAnalyticsResponse.ReviewMetric;
import com.agencecolis.provider.web.dto.PublicReviewsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AgencyAnalyticsService {

    private static final int MAX_RANGE_DAYS = 366;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE;

    private final ProfileRepository profileRepository;
    private final ShopViewRepository shopViewRepository;
    private final AgencyReviewRepository agencyReviewRepository;
    private final AgencyActivity agencyActivity;
    private final ShipperNames shipperNames;

    @Transactional(readOnly = true)
    public AgencyAnalyticsResponse forAgency(JwtPrincipal principal, LocalDate from, LocalDate to) {
        Profile profile = requireAgency(principal);
        if (from == null || to == null || from.isAfter(to)) {
            throw new BadRequestException("Invalid analytics date range.");
        }
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days > MAX_RANGE_DAYS) {
            throw new BadRequestException("Invalid analytics date range.");
        }

        ZoneId zone = ZoneId.systemDefault();
        Instant currentFrom = startOfDay(from, zone);
        Instant currentTo = startOfDay(to.plusDays(1), zone);
        Instant previousFrom = startOfDay(from.minusDays(days), zone);

        long impressions = shopViewRepository.countByProfileIdAndViewedAtGreaterThanEqualAndViewedAtLessThan(
                profile.getId(), currentFrom, currentTo);
        long previousImpressions = shopViewRepository.countByProfileIdAndViewedAtGreaterThanEqualAndViewedAtLessThan(
                profile.getId(), previousFrom, currentFrom);

        AgencyActivity.Counts activity = agencyActivity.counts(principal.id(), currentFrom, currentTo);
        AgencyActivity.Counts previousActivity = agencyActivity.counts(principal.id(), previousFrom, currentFrom);

        List<AgencyReview> reviews = agencyReviewRepository
                .findByProfileIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(
                        profile.getId(), currentFrom, currentTo);
        long previousReviews = agencyReviewRepository.countByProfileIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                profile.getId(), previousFrom, currentFrom);

        return new AgencyAnalyticsResponse(
                new AgencyAnalyticsResponse.DateRange(from.format(DAY), to.format(DAY)),
                new Metric(impressions, changePercent(impressions, previousImpressions)),
                new RequestMetric(
                        activity.requests(),
                        changePercent(activity.requests(), previousActivity.requests()),
                        ratioPercent(activity.requests(), impressions)
                ),
                new ParcelMetric(
                        activity.paidShipments(),
                        changePercent(activity.paidShipments(), previousActivity.paidShipments()),
                        ratioPercent(activity.paidShipments(), activity.requests())
                ),
                reviewMetric(reviews, previousReviews),
                reviews.stream().map(review -> toItem(review, zone)).toList()
        );
    }

    @Transactional(readOnly = true)
    public PublicReviewsResponse publicReviews(UUID providerUserId, int limit) {
        int capped = Math.min(Math.max(limit, 1), 100);
        Profile profile = requireAgencyProfile(providerUserId);
        ZoneId zone = ZoneId.systemDefault();
        List<ReviewItem> items = agencyReviewRepository
                .findByProfileIdOrderByCreatedAtDesc(profile.getId(), PageRequest.of(0, capped))
                .stream()
                .map(review -> toItem(review, zone))
                .toList();
        int count = profile.getReviewCount() != null ? profile.getReviewCount() : 0;
        return new PublicReviewsResponse(profile.getUserId(), profile.getRating(), count, items);
    }

    @Transactional(readOnly = true)
    public Optional<ReviewItem> shipperReview(JwtPrincipal principal, UUID providerUserId) {
        if (principal.role() != Role.SHIPPER) {
            throw new ForbiddenException("Shipper role required.");
        }
        Profile profile = requireAgencyProfile(providerUserId);
        return agencyReviewRepository
                .findByProfileIdAndAuthorUserId(profile.getId(), principal.id())
                .map(review -> toItem(review, ZoneId.systemDefault()));
    }

    @Transactional
    public ReviewItem submitReview(JwtPrincipal principal, UUID providerUserId, int rating, String comment) {
        if (principal.role() != Role.SHIPPER) {
            throw new ForbiddenException("Shipper role required.");
        }
        if (rating < 1 || rating > 5) {
            throw new BadRequestException("Rating must be between 1 and 5.");
        }
        String text = comment == null ? "" : comment.trim();
        if (text.length() > 500) {
            throw new BadRequestException("Review comment is too long.");
        }
        Profile profile = profileRepository.findByUserId(providerUserId)
                .filter(candidate -> "AGENCY".equals(candidate.getKind()))
                .orElseThrow(() -> new NotFoundException("Provider not found."));
        if (!agencyActivity.hasRequest(providerUserId, principal.id())) {
            throw new BadRequestException("You cannot review this agency.");
        }

        String authorLabel = authorLabel(principal.id());
        Instant now = Instant.now();
        AgencyReview review = agencyReviewRepository.findByProfileIdAndAuthorUserId(profile.getId(), principal.id())
                .orElseGet(() -> agencyReviewRepository.save(new AgencyReview(
                        UUID.randomUUID(),
                        profile.getId(),
                        principal.id(),
                        authorLabel,
                        rating,
                        text,
                        now
                )));
        review.revise(authorLabel, rating, text, now);
        refreshSummary(profile);
        return toItem(review, ZoneId.systemDefault());
    }

    private void refreshSummary(Profile profile) {
        List<AgencyReview> all = agencyReviewRepository.findByProfileId(profile.getId());
        if (all.isEmpty()) {
            profile.replaceReviewSummary(null, 0);
            return;
        }
        double average = all.stream().mapToInt(AgencyReview::getRating).average().orElse(0);
        BigDecimal rating = BigDecimal.valueOf(average).setScale(1, RoundingMode.HALF_UP);
        profile.replaceReviewSummary(rating, all.size());
    }

    private String authorLabel(UUID shipperId) {
        String name = shipperNames.namesById(List.of(shipperId)).get(shipperId);
        if (name == null || name.isBlank()) {
            return "Client";
        }
        return name.length() <= 80 ? name : name.substring(0, 80);
    }

    private static ReviewMetric reviewMetric(List<AgencyReview> reviews, long previousCount) {
        long count = reviews.size();
        if (count == 0) {
            return new ReviewMetric(0, changePercent(0, previousCount), null, null);
        }
        double average = reviews.stream().mapToInt(AgencyReview::getRating).average().orElse(0);
        long positive = reviews.stream().filter(review -> review.getRating() >= 4).count();
        return new ReviewMetric(
                count,
                changePercent(count, previousCount),
                round1(average),
                ratioPercent(positive, count)
        );
    }

    private static ReviewItem toItem(AgencyReview review, ZoneId zone) {
        String day = review.getCreatedAt().atZone(zone).toLocalDate().format(DAY);
        return new ReviewItem(review.getId(), review.getAuthorLabel(), review.getRating(), review.getComment(), day);
    }

    private Profile requireAgencyProfile(UUID providerUserId) {
        Profile profile = profileRepository.findByUserId(providerUserId)
                .filter(candidate -> "AGENCY".equals(candidate.getKind()))
                .orElseThrow(() -> new NotFoundException("Provider not found."));
        return profile;
    }

    private Profile requireAgency(JwtPrincipal principal) {
        if (principal.role() != Role.PROVIDER) {
            throw new ForbiddenException("Agency account required.");
        }
        Profile profile = profileRepository.findByUserId(principal.id())
                .orElseThrow(() -> new NotFoundException("Provider profile not found."));
        if (!"AGENCY".equals(profile.getKind())) {
            throw new ForbiddenException("Agency account required.");
        }
        return profile;
    }

    private static Instant startOfDay(LocalDate day, ZoneId zone) {
        return day.atStartOfDay(zone).toInstant();
    }

    private static Double changePercent(long current, long previous) {
        if (previous == 0) {
            return current == 0 ? 0d : null;
        }
        return round1((current - previous) * 100.0 / previous);
    }

    private static Double ratioPercent(long part, long whole) {
        if (whole == 0) {
            return null;
        }
        return round1(part * 100.0 / whole);
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
