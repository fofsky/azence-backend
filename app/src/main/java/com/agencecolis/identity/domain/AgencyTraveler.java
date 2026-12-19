package com.agencecolis.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "agency_travelers", schema = "identity")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AgencyTraveler {

    @Id
    private UUID id;

    @Column(name = "agency_id", nullable = false)
    private UUID agencyId;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(nullable = false, unique = true, length = 80)
    private String login;

    @Column(name = "id_document_number", length = 64)
    private String idDocumentNumber;

    @Column(name = "destination_country", nullable = false, length = 80)
    private String destinationCountry;

    @Column(name = "active_trip_barcode", length = 64)
    private String activeTripBarcode;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "mobile_access_enabled", nullable = false)
    private boolean mobileAccessEnabled;

    @Column(name = "can_confirm_handover", nullable = false)
    private boolean canConfirmHandover;

    @Column(name = "badge_photo_key", length = 64)
    private String badgePhotoKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public AgencyTraveler(
            UUID id,
            UUID agencyId,
            String fullName,
            String login,
            String idDocumentNumber,
            String destinationCountry,
            boolean canConfirmHandover,
            Instant createdAt
    ) {
        this.id = id;
        this.agencyId = agencyId;
        this.fullName = fullName;
        this.login = login;
        this.idDocumentNumber = blankToNull(idDocumentNumber);
        this.destinationCountry = destinationCountry;
        this.status = "AVAILABLE";
        this.mobileAccessEnabled = true;
        this.canConfirmHandover = canConfirmHandover;
        this.createdAt = createdAt;
    }

    public void setBadgePhotoKey(String badgePhotoKey) {
        this.badgePhotoKey = badgePhotoKey;
    }

    public void updateProfile(String fullName, String idDocumentNumber, String destinationCountry) {
        this.fullName = fullName;
        if (idDocumentNumber != null && !idDocumentNumber.isBlank()) {
            this.idDocumentNumber = idDocumentNumber.trim();
        }
        this.destinationCountry = destinationCountry;
    }

    public void setMobileAccess(boolean enabled) {
        this.mobileAccessEnabled = enabled;
        if (!enabled) {
            this.canConfirmHandover = false;
        }
        if (enabled && "SUSPENDED".equals(status)) {
            this.status = activeTripBarcode == null ? "AVAILABLE" : "IN_TRANSIT";
        }
    }

    public void setHandoverPermission(boolean enabled) {
        if (!mobileAccessEnabled || "SUSPENDED".equals(status)) {
            throw new IllegalStateException("Handover permission unavailable.");
        }
        this.canConfirmHandover = enabled;
    }

    public void setSuspended(boolean suspended) {
        if (suspended) {
            this.status = "SUSPENDED";
            this.mobileAccessEnabled = false;
            this.canConfirmHandover = false;
            return;
        }
        this.status = activeTripBarcode == null ? "AVAILABLE" : "IN_TRANSIT";
        this.mobileAccessEnabled = true;
    }

    public boolean allowsMobileLogin() {
        return mobileAccessEnabled && !"SUSPENDED".equals(status);
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
