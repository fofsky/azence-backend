package com.agencecolis.admin.access;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

@Entity
@Table(name = "admin_permissions", schema = "identity")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminPermissionGrant {

    @EmbeddedId
    private Key key;

    public AdminPermissionGrant(UUID userId, String permission) {
        this.key = new Key(userId, permission);
    }

    @Embeddable
    @Getter
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    @EqualsAndHashCode
    public static class Key implements Serializable {

        @Column(name = "user_id")
        private UUID userId;

        @Column(name = "permission", length = 64)
        private String permission;

        public Key(UUID userId, String permission) {
            this.userId = userId;
            this.permission = permission;
        }
    }
}
