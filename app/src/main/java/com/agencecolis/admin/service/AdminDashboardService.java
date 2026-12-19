package com.agencecolis.admin.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.admin.web.dto.AdminDashboardResponse;
import com.agencecolis.admin.web.dto.AdminDashboardResponse.Hero;
import com.agencecolis.admin.web.dto.AdminDashboardResponse.Period;
import com.agencecolis.admin.web.dto.AdminDashboardResponse.SeriesPoint;
import com.agencecolis.admin.web.dto.AdminDashboardResponse.StalledShipment;
import com.agencecolis.admin.web.dto.AdminDashboardResponse.Stat;
import com.agencecolis.admin.web.dto.AdminDashboardResponse.Weekday;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.logistics.domain.ParcelRequest;
import com.agencecolis.logistics.domain.Shipment;
import com.agencecolis.logistics.domain.StepEvent;
import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.repo.ParcelRequestRepository;
import com.agencecolis.logistics.repo.ShipmentRepository;
import com.agencecolis.logistics.repo.StepEventRepository;
import com.agencecolis.logistics.repo.TripRepository;
import com.agencecolis.payments.domain.Customer;
import com.agencecolis.payments.domain.Subscription;
import com.agencecolis.payments.domain.SubscriptionGrant;
import com.agencecolis.payments.repo.CustomerRepository;
import com.agencecolis.payments.repo.SubscriptionGrantRepository;
import com.agencecolis.payments.repo.SubscriptionRepository;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.repo.ProfileRepository;
import com.agencecolis.provider.repo.VerificationCaseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminDashboardService {

    private static final DateTimeFormatter SERIES_LABEL = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH);
    private static final String[] WEEKDAY_LABELS = {"Dim", "Lun", "Mar", "Mer", "Jeu", "Ven", "Sam"};
    private static final int STALLED_DAYS = 2;
    private static final int STALLED_LIMIT = 20;

    private final ProfileRepository profileRepository;
    private final VerificationCaseRepository verificationCaseRepository;
    private final ParcelRequestRepository parcelRequestRepository;
    private final ShipmentRepository shipmentRepository;
    private final UserRepository userRepository;
    private final SubscriptionGrantRepository grantRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final CustomerRepository customerRepository;
    private final StepEventRepository stepEventRepository;
    private final TripRepository tripRepository;
    private final AdminAccess adminAccess;

    @Transactional(readOnly = true)
    public AdminDashboardResponse dashboard(JwtPrincipal principal) {
        adminAccess.require(principal, AdminPermission.DASHBOARD_READ);
        SubscriptionSnapshot subscriptions = loadSubscriptions();
        int decisionRate = decisionRate();
        List<StalledShipment> stalled = stalledShipments();
        return new AdminDashboardResponse(
                Map.of(
                        "7", period(7, subscriptions, decisionRate),
                        "30", period(30, subscriptions, decisionRate)
                ),
                stalled
        );
    }

    private Period period(int days, SubscriptionSnapshot subscriptions, int decisionRate) {
        Instant boundary = Instant.now().minus(days, ChronoUnit.DAYS);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate start = today.minusDays(days - 1L);
        return new Period(
                stats(boundary),
                hero(today, today.minusDays(days), subscriptions),
                series(start, today, subscriptions),
                weekdays(start, today),
                decisionRate
        );
    }

    private List<Stat> stats(Instant boundary) {
        long reviews = profileRepository.countByVerificationStatusIgnoreCase("pending");
        long reviewsBefore = pendingReviewsCreatedBefore(boundary);

        long pendingRequests = parcelRequestRepository.countByStatusIgnoreCase("pending");
        long pendingRequestsBefore = parcelRequestRepository.countByStatusIgnoreCaseAndCreatedAtBefore("pending", boundary);

        long activeShipments = shipmentRepository.countByCurrentStepNot("DELIVERED");
        long activeShipmentsBefore = shipmentRepository.countActiveCreatedBefore(boundary);

        long suspended = userRepository.countByAuthStatusIgnoreCase("suspended");
        long suspendedBefore = userRepository.countByAuthStatusIgnoreCaseAndCreatedAtBefore("suspended", boundary);

        return List.of(
                stat("Pièces en revue", reviews, reviewsBefore, "/providers?status=review"),
                stat("Demandes en attente", pendingRequests, pendingRequestsBefore, "/requests?status=pending"),
                stat("Colis en cours", activeShipments, activeShipmentsBefore, "/shipments?status=active"),
                stat("Comptes suspendus", suspended, suspendedBefore, "/shippers?suspended=1")
        );
    }

    private Stat stat(String label, long value, long previous, String to) {
        return new Stat(label, value, delta(value, previous), previous, to);
    }

    private long pendingReviewsCreatedBefore(Instant boundary) {
        List<Profile> pending = profileRepository.findAll().stream()
                .filter(profile -> "pending".equalsIgnoreCase(profile.getVerificationStatus()))
                .toList();
        if (pending.isEmpty()) {
            return 0;
        }
        Set<UUID> userIds = pending.stream().map(Profile::getUserId).collect(Collectors.toSet());
        Map<UUID, Instant> created = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getCreatedAt));
        return pending.stream()
                .filter(profile -> {
                    Instant at = created.get(profile.getUserId());
                    return at != null && at.isBefore(boundary);
                })
                .count();
    }

    private Hero hero(LocalDate today, LocalDate previousDay, SubscriptionSnapshot subscriptions) {
        long value = subscriptions.activeOn(today);
        long previous = subscriptions.activeOn(previousDay);
        return new Hero(value, delta(value, previous), previous);
    }

    private List<SeriesPoint> series(LocalDate start, LocalDate end, SubscriptionSnapshot subscriptions) {
        long span = ChronoUnit.DAYS.between(start, end) + 1;
        int buckets = span <= 7 ? 7 : 8;
        List<SeriesPoint> points = new ArrayList<>(buckets);
        for (int index = 0; index < buckets; index++) {
            long offset = Math.round((index + 1L) * span / (double) buckets) - 1;
            LocalDate day = start.plusDays(Math.max(0, offset));
            if (day.isAfter(end)) {
                day = end;
            }
            points.add(new SeriesPoint(SERIES_LABEL.format(day), subscriptions.activeOn(day)));
        }
        return points;
    }

    private List<Weekday> weekdays(LocalDate start, LocalDate end) {
        Instant from = start.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = end.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        long[] counts = new long[7];
        for (StepEvent event : stepEventRepository.findAll()) {
            if (event.getConfirmedAt().isBefore(from) || !event.getConfirmedAt().isBefore(to)) {
                continue;
            }
            int day = event.getConfirmedAt().atZone(ZoneOffset.UTC).getDayOfWeek().getValue() % 7;
            counts[day] += 1;
        }
        long peak = 0;
        int peakIndex = 0;
        for (int index = 0; index < counts.length; index++) {
            if (counts[index] >= peak) {
                peak = counts[index];
                peakIndex = index;
            }
        }
        List<Weekday> bars = new ArrayList<>(7);
        for (int index = 0; index < 7; index++) {
            bars.add(new Weekday(WEEKDAY_LABELS[index], counts[index], index == peakIndex && peak > 0));
        }
        return bars;
    }

    private int decisionRate() {
        long pending = verificationCaseRepository.countByStatusIgnoreCase("pending");
        long approved = verificationCaseRepository.countByStatusIgnoreCase("approved");
        long rejected = verificationCaseRepository.countByStatusIgnoreCase("rejected");
        long decided = approved + rejected;
        if (decided + pending == 0) {
            return 0;
        }
        return (int) Math.round(100.0 * decided / (decided + pending));
    }

    private List<StalledShipment> stalledShipments() {
        List<Shipment> open = shipmentRepository.findAll().stream()
                .filter(shipment -> shipment.getCurrentStep() != null && !"DELIVERED".equalsIgnoreCase(shipment.getCurrentStep()))
                .toList();
        if (open.isEmpty()) {
            return List.of();
        }
        Set<UUID> requestIds = open.stream().map(Shipment::getRequestId).collect(Collectors.toSet());
        Map<UUID, ParcelRequest> requests = parcelRequestRepository.findAllById(requestIds).stream()
                .collect(Collectors.toMap(ParcelRequest::getId, Function.identity()));
        Set<UUID> tripIds = requests.values().stream().map(ParcelRequest::getTripId).collect(Collectors.toSet());
        Map<UUID, Trip> trips = tripRepository.findAllById(tripIds).stream()
                .collect(Collectors.toMap(Trip::getId, Function.identity()));
        Set<UUID> shipmentIds = open.stream().map(Shipment::getId).collect(Collectors.toSet());
        Map<UUID, Instant> lastMove = new HashMap<>();
        for (StepEvent event : stepEventRepository.findByShipmentIdIn(shipmentIds)) {
            lastMove.merge(event.getShipmentId(), event.getConfirmedAt(), (left, right) -> left.isAfter(right) ? left : right);
        }
        Instant now = Instant.now();
        return open.stream()
                .map(shipment -> {
                    ParcelRequest request = requests.get(shipment.getRequestId());
                    Trip trip = request == null ? null : trips.get(request.getTripId());
                    Instant last = lastMove.getOrDefault(shipment.getId(),
                            request == null ? now : request.getCreatedAt());
                    long days = Math.max(0, Duration.between(last, now).toDays());
                    String route = trip == null ? "—" : trip.getDepartureCity() + " → " + trip.getDestinationCity();
                    double weight = request == null ? 0 : request.getWeightKg().doubleValue();
                    return new StalledShipmentRow(shipment, route, weight, days, uiStep(shipment.getCurrentStep()));
                })
                .filter(row -> row.days >= STALLED_DAYS)
                .sorted(Comparator.comparingLong(StalledShipmentRow::days).reversed())
                .limit(STALLED_LIMIT)
                .map(row -> new StalledShipment(
                        row.shipment.getId().toString(),
                        row.shipment.getTrackingCode(),
                        row.route,
                        row.step,
                        (int) row.days,
                        row.weightKg
                ))
                .toList();
    }

    private static String uiStep(String raw) {
        if (raw == null) {
            return "deposit";
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "IN_TRANSIT", "TRANSIT" -> "transit";
            case "ARRIVED", "ARRIVAL" -> "arrived";
            case "DELIVERED" -> "delivered";
            default -> "deposit";
        };
    }

    private SubscriptionSnapshot loadSubscriptions() {
        List<SubscriptionGrant> grants = grantRepository.findAll();
        Map<UUID, UUID> customerToProvider = customerRepository.findAll().stream()
                .collect(Collectors.toMap(Customer::getId, Customer::getProviderId, (left, right) -> left));
        Set<UUID> stripeActive = new HashSet<>();
        Map<UUID, List<Subscription>> byCustomer = subscriptionRepository.findAll().stream()
                .collect(Collectors.groupingBy(Subscription::getCustomerId));
        for (Map.Entry<UUID, List<Subscription>> entry : byCustomer.entrySet()) {
            Subscription latest = entry.getValue().stream()
                    .max(Comparator.comparing(Subscription::getRenewalAt, Comparator.nullsLast(Comparator.naturalOrder())))
                    .orElse(null);
            if (latest != null && isStripeActive(latest.getStatus())) {
                UUID providerId = customerToProvider.get(entry.getKey());
                if (providerId != null) {
                    stripeActive.add(providerId);
                }
            }
        }
        return new SubscriptionSnapshot(grants, stripeActive);
    }

    private static boolean isStripeActive(String status) {
        if (status == null) {
            return false;
        }
        String normalized = status.trim().toLowerCase(Locale.ROOT);
        return "active".equals(normalized) || "trialing".equals(normalized);
    }

    private static double delta(long value, long previous) {
        if (previous == 0) {
            return value == 0 ? 0 : 100;
        }
        return Math.round((value - previous) * 1000.0 / previous) / 10.0;
    }

    private record StalledShipmentRow(Shipment shipment, String route, double weightKg, long days, String step) {
    }

    private record SubscriptionSnapshot(List<SubscriptionGrant> grants, Set<UUID> stripeActiveProviders) {
        long activeOn(LocalDate day) {
            Set<UUID> active = new HashSet<>();
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            if (day.equals(today)) {
                active.addAll(stripeActiveProviders);
            }
            for (SubscriptionGrant grant : grants) {
                if (grant.isRefunded()) {
                    continue;
                }
                if (!day.isBefore(grant.getStartedOn()) && !day.isAfter(grant.getEndedOn())) {
                    active.add(grant.getProviderId());
                }
            }
            return active.size();
        }
    }
}