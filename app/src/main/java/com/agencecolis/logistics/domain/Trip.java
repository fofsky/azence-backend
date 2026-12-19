package com.agencecolis.logistics.domain;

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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "trips", schema = "logistics")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Trip {

    @Id
    private UUID id;

    @Column(name = "trip_code", nullable = false, unique = true)
    private UUID tripCode;

    @Column(name = "provider_id", nullable = false)
    private UUID providerId;

    @Column(name = "departure_city", nullable = false, length = 80)
    private String departureCity;

    @Column(name = "destination_city", nullable = false, length = 80)
    private String destinationCity;

    @Column(name = "flight_date", nullable = false)
    private LocalDate flightDate;

    @Column(name = "price_per_kg_cents", nullable = false)
    private long pricePerKgCents;

    @Column(name = "remaining_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal remainingKg;

    @Column(name = "deposit_address", nullable = false, length = 240)
    private String depositAddress;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "provider_verified", nullable = false)
    private boolean providerVerified;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "trip_parcel_types", schema = "logistics", joinColumns = @JoinColumn(name = "trip_id"))
    @Column(name = "label", nullable = false, length = 80)
    private List<String> parcelTypes = new ArrayList<>();

    public Trip(
            UUID id,
            UUID providerId,
            String departureCity,
            String destinationCity,
            LocalDate flightDate,
            long pricePerKgCents,
            BigDecimal remainingKg,
            String depositAddress,
            List<String> parcelTypes,
            boolean providerVerified
    ) {
        this.id = id;
        this.tripCode = UUID.randomUUID();
        this.providerId = providerId;
        this.departureCity = departureCity;
        this.destinationCity = destinationCity;
        this.flightDate = flightDate;
        this.pricePerKgCents = pricePerKgCents;
        this.remainingKg = remainingKg;
        this.depositAddress = depositAddress;
        this.status = "draft";
        this.providerVerified = providerVerified;
        this.parcelTypes = parcelTypes == null ? new ArrayList<>() : new ArrayList<>(parcelTypes);
    }

    public void revise(
            String departureCity,
            String destinationCity,
            LocalDate flightDate,
            long pricePerKgCents,
            BigDecimal remainingKg,
            String depositAddress,
            List<String> parcelTypes
    ) {
        this.departureCity = departureCity;
        this.destinationCity = destinationCity;
        this.flightDate = flightDate;
        this.pricePerKgCents = pricePerKgCents;
        this.remainingKg = remainingKg;
        this.depositAddress = depositAddress;
        this.parcelTypes.clear();
        this.parcelTypes.addAll(parcelTypes);
    }

    public void publish() {
        this.status = "published";
    }

    public void pause() {
        this.status = "paused";
    }

    public void close() {
        this.status = "closed";
    }

    public void setProviderVerified(boolean providerVerified) {
        this.providerVerified = providerVerified;
    }

    public void reserveKg(BigDecimal weightKg) {
        this.remainingKg = this.remainingKg.subtract(weightKg);
    }

    public void adjustReservedKg(BigDecimal previousKg, BigDecimal nextKg) {
        this.remainingKg = this.remainingKg.add(previousKg).subtract(nextKg);
    }
}
