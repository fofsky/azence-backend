package com.agencecolis.logistics.domain;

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
@Table(name = "handovers", schema = "logistics")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Handover {

    @Id
    @Column(name = "shipment_id")
    private UUID shipmentId;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(nullable = false, length = 24)
    private String mode;

    @Column(name = "recipient_pin", nullable = false, length = 6)
    private String recipientPin;

    @Column(name = "proof_note", length = 200)
    private String proofNote;

    @Column(name = "arrived_at")
    private Instant arrivedAt;

    @Column(name = "handed_over_at")
    private Instant handedOverAt;

    /** Compte qui a confirmé la remise : agence ou voyageur. Null tant que personne n’a confirmé. */
    @Column(name = "handed_over_by")
    private UUID handedOverBy;

    public Handover(UUID shipmentId, String status, String pin, Instant arrivedAt) {
        this.shipmentId = shipmentId;
        this.status = status;
        this.mode = "AGENCY_OFFICE";
        this.recipientPin = pin;
        this.arrivedAt = arrivedAt;
    }

    /** Colis arrivé dans la ville de destination : le destinataire peut retirer. */
    public void markReadyForPickup(Instant at) {
        if ("DELIVERED".equals(status) || "DISPUTE".equals(status)) {
            return;
        }
        this.status = "READY_FOR_PICKUP";
        this.arrivedAt = at;
    }

    /** Encore en route : pas prêt pour le retrait. */
    public void markInTransit() {
        if ("DELIVERED".equals(status) || "DISPUTE".equals(status)) {
            return;
        }
        this.status = "IN_TRANSIT";
    }

    /** L’étape colis est déjà Remis : le dossier de remise est livré et ne se confirme plus. */
    public void closeBecauseShipmentDelivered(Instant at) {
        if ("DELIVERED".equals(status) || "DISPUTE".equals(status)) {
            return;
        }
        this.status = "DELIVERED";
        if (handedOverAt == null) {
            this.handedOverAt = at;
        }
        if (arrivedAt == null) {
            this.arrivedAt = at;
        }
    }

    public void assignHandedOverBy(UUID userId) {
        this.handedOverBy = userId;
    }

    public void markDelivered(String proofNote, Instant at) {
        this.status = "DELIVERED";
        this.proofNote = proofNote;
        this.handedOverAt = at;
        if (arrivedAt == null) {
            this.arrivedAt = at;
        }
    }

    /** Remise confirmée depuis l’app voyageur : même clôture, comptée à part du bureau. */
    public void markDeliveredByTraveler(String proofNote, Instant at) {
        markDelivered(proofNote, at);
        this.mode = "TRAVELER_DIRECT";
    }
}
