package com.agencecolis.provider.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Table(name = "verification_cases", schema = "provider")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VerificationCase {

    @Id
    private UUID id;

    @Column(name = "profile_id", nullable = false)
    private UUID profileId;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    public VerificationCase(UUID id, UUID profileId) {
        this.id = id;
        this.profileId = profileId;
        this.status = "pending";
    }

    public void decide(String status, String rejectionReason) {
        this.status = status;
        this.rejectionReason = rejectionReason;
    }
}
