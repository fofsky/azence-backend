package com.agencecolis.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "admin_trusted_devices", schema = "identity")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminTrustedDevice {

    @EmbeddedId
    private Key key;

    @Setter
    @Column(name = "last_logout_at")
    private Instant lastLogoutAt;

    @Column(name = "money_confirmed_at")
    private Instant moneyConfirmedAt;

    public AdminTrustedDevice(UUID userId, String deviceId) {
        this.key = new Key(userId, deviceId);
    }

    public void recordLogout(Instant at) {
        this.lastLogoutAt = at;
    }

    public void confirmMoney(Instant at) {
        this.moneyConfirmedAt = at;
    }

    public void clearMoneyConfirmation() {
        this.moneyConfirmedAt = null;
    }

    @Embeddable
    @Getter
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    @EqualsAndHashCode
    public static class Key implements Serializable {

        @Column(name = "user_id")
        private UUID userId;

        @Column(name = "device_id", length = 64)
        private String deviceId;

        public Key(UUID userId, String deviceId) {
            this.userId = userId;
            this.deviceId = deviceId;
        }
    }
}
