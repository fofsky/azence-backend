package com.agencecolis.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Table(name = "platform_settings", schema = "admin")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlatformSettings {

    public static final UUID SINGLETON_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Id
    private UUID id;

    @Column(name = "agencies_open", nullable = false)
    private boolean agenciesOpen;

    @Column(name = "trips_open", nullable = false)
    private boolean tripsOpen;

    @Column(name = "promos_enabled", nullable = false)
    private boolean promosEnabled;

    @Column(name = "disputes_enabled", nullable = false)
    private boolean disputesEnabled;

    @Column(name = "payments_enabled", nullable = false)
    private boolean paymentsEnabled;

    @Column(name = "payouts_enabled", nullable = false)
    private boolean payoutsEnabled;

    public void update(
            boolean agenciesOpen,
            boolean tripsOpen,
            boolean promosEnabled,
            boolean disputesEnabled,
            boolean paymentsEnabled,
            boolean payoutsEnabled
    ) {
        this.agenciesOpen = agenciesOpen;
        this.tripsOpen = tripsOpen;
        this.promosEnabled = promosEnabled;
        this.disputesEnabled = disputesEnabled;
        this.paymentsEnabled = paymentsEnabled;
        this.payoutsEnabled = payoutsEnabled;
    }
}