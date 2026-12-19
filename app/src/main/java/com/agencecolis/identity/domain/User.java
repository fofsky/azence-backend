package com.agencecolis.identity.domain;

import com.agencecolis.platform.identity.ProviderKind;
import com.agencecolis.platform.identity.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users", schema = "identity")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 320)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider_kind", length = 16)
    private ProviderKind providerKind;

    @Column(name = "phone_country_iso", length = 2)
    private String phoneCountryIso;

    @Setter
    @Column(length = 32)
    private String phone;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Setter
    @Column(name = "auth_status", nullable = false, length = 16)
    private String authStatus;

    @Setter
    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "last_logout_at")
    private Instant lastLogoutAt;

    @Column(name = "super_admin", nullable = false)
    private boolean superAdmin;

    @Column(name = "display_name", length = 160)
    private String displayName;

    public User(
            UUID id,
            String email,
            Role role,
            ProviderKind providerKind,
            String phoneCountryIso,
            String phone,
            Instant createdAt
    ) {
        this.id = id;
        this.email = email;
        this.role = role;
        this.providerKind = providerKind;
        this.phoneCountryIso = phoneCountryIso;
        this.phone = phone;
        this.createdAt = createdAt;
        this.authStatus = "active";
        this.lastLoginAt = null;
        this.superAdmin = false;
    }

    public void setSuperAdmin(boolean superAdmin) {
        this.superAdmin = superAdmin;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public void assignRole(Role role) {
        this.role = role;
        if (role != Role.PROVIDER) {
            this.providerKind = null;
        }
    }

    public void changeContact(String email, String phone) {
        this.email = email;
        this.phone = phone;
    }

    public void recordLogin(Instant at) {
        this.lastLoginAt = at;
    }

    public void recordLogout(Instant at) {
        this.lastLogoutAt = at;
    }

    public void setAuthStatus(String status) {
        this.authStatus = status;
    }
}