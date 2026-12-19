package com.agencecolis.platform.security;

import com.agencecolis.platform.identity.ProviderKind;
import com.agencecolis.platform.identity.Role;

import java.util.UUID;

public record JwtPrincipal(UUID id, String email, Role role, ProviderKind kind) {
}
