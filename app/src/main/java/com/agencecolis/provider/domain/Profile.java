package com.agencecolis.provider.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "profiles", schema = "provider")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Profile {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, unique = true)
    private UUID userId;

    @Column(nullable = false, length = 16)
    private String kind;

    @Column(name = "display_name", nullable = false, length = 160)
    private String displayName;

    @Column(columnDefinition = "text")
    private String bio;

    @Column(name = "cover_key", length = 255)
    private String coverKey;

    @Column(name = "verification_status", nullable = false, length = 16)
    private String verificationStatus;

    @Column(precision = 2, scale = 1)
    private BigDecimal rating;

    @Column(name = "review_count")
    private Integer reviewCount;

    @Column(name = "completed_deliveries", nullable = false)
    private int completedDeliveries;

    @Column(length = 20)
    private String phone;

    @Column(name = "phone_public", nullable = false)
    private boolean phonePublic;

    @Column(nullable = false)
    private boolean suspended;

    @Column(name = "suspension_reason", length = 500)
    private String suspensionReason;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "drop_off_points", schema = "provider", joinColumns = @JoinColumn(name = "profile_id"))
    @Column(name = "label", nullable = false, length = 160)
    private List<String> dropOffPoints = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "destination_countries", schema = "provider", joinColumns = @JoinColumn(name = "profile_id"))
    @Column(name = "label", nullable = false, length = 80)
    private List<String> destinationCountries = new ArrayList<>();

    public Profile(UUID id, UUID userId, String kind, String displayName) {
        this.id = id;
        this.userId = userId;
        this.kind = kind;
        this.displayName = displayName;
        this.verificationStatus = "unverified";
        this.completedDeliveries = 0;
        this.phonePublic = false;
        this.suspended = false;
        this.suspensionReason = null;
    }

    public void assignPhone(String phone) {
        this.phone = phone == null || phone.isBlank() ? null : phone.trim();
    }

    public void updateProfile(String displayName, String bio, String coverKey, String phone,
                               boolean phonePublic, List<String> dropOffPoints) {
        this.displayName = displayName;
        this.bio = bio;
        this.coverKey = coverKey;
        this.phone = phone == null || phone.isBlank() ? null : phone.trim();
        this.phonePublic = phonePublic;
        this.dropOffPoints = dropOffPoints == null ? new ArrayList<>() : new ArrayList<>(dropOffPoints);
    }

    private static final int MAX_DESTINATION_COUNTRIES = 30;

    public void replaceDestinationCountries(List<String> countries) {
        this.destinationCountries = normalizeDestinationCountries(countries);
    }

    private static List<String> normalizeDestinationCountries(List<String> countries) {
        if (countries == null || countries.isEmpty()) {
            return new ArrayList<>();
        }
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String raw : countries) {
            if (raw == null) {
                continue;
            }
            String trimmed = raw.trim();
            if (trimmed.isEmpty() || trimmed.length() > 80) {
                continue;
            }
            boolean exists = unique.stream().anyMatch(item -> item.equalsIgnoreCase(trimmed));
            if (!exists) {
                unique.add(trimmed);
            }
            if (unique.size() >= MAX_DESTINATION_COUNTRIES) {
                break;
            }
        }
        return new ArrayList<>(unique);
    }

    public void updateVerificationStatus(String status) {
        this.verificationStatus = status;
    }

    public void replaceReviewSummary(BigDecimal rating, int reviewCount) {
        this.rating = rating;
        this.reviewCount = reviewCount;
    }

    public void suspend(String reason) {
        this.suspended = true;
        this.suspensionReason = reason == null || reason.isBlank() ? null : reason.trim();
    }

    public void reactivate() {
        this.suspended = false;
        this.suspensionReason = null;
    }
}
