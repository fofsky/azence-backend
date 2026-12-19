package com.agencecolis.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Table(name = "shipper_profiles", schema = "identity")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class ShipperProfile {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "first_name", nullable = false, length = 80)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 80)
    private String lastName;

    @Column(name = "avatar_key", length = 255)
    private String avatarKey;

    @Column(nullable = false)
    private boolean suspended;

    @Column(name = "suspension_reason", length = 500)
    private String suspensionReason;

    public void update(String firstName, String lastName, String avatarKey) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.avatarKey = avatarKey;
    }

    public void suspend(String reason) {
        this.suspended = true;
        this.suspensionReason = reason == null ? null : reason.trim();
    }

    public void reactivate() {
        this.suspended = false;
        this.suspensionReason = null;
    }
}
