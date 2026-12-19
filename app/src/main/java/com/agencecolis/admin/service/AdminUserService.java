package com.agencecolis.admin.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.admin.web.dto.AdminUserResponse;
import com.agencecolis.identity.AccountAccess;
import com.agencecolis.identity.AccountDirectory;
import com.agencecolis.identity.AccountDirectory.Account;
import com.agencecolis.identity.ShipperDirectory;
import com.agencecolis.identity.service.MoneyStepUpService;
import com.agencecolis.identity.domain.AgencyTraveler;
import com.agencecolis.identity.repo.AgencyTravelerRepository;
import com.agencecolis.payments.ProviderBilling;
import com.agencecolis.provider.domain.Profile;
import com.agencecolis.provider.repo.ProfileRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.provider.ProviderAccess;
import com.agencecolis.provider.ProviderNames;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final AccountDirectory accountDirectory;
    private final AccountAccess accountAccess;
    private final ShipperDirectory shipperDirectory;
    private final ProviderAccess providerAccess;
    private final ProviderNames providerNames;
    private final ProviderBilling providerBilling;
    private final MoneyStepUpService moneyStepUpService;
    private final ProfileRepository profileRepository;
    private final AgencyTravelerRepository agencyTravelerRepository;
    private final AdminAccess adminAccess;

    @Transactional(readOnly = true)
    public List<AdminUserResponse> list(JwtPrincipal principal) {
        adminAccess.require(principal, AdminPermission.USERS_READ);
        return present(accountDirectory.list());
    }

    @Transactional
    public AdminUserResponse create(JwtPrincipal principal, String kind, String displayName, String email) {
        adminAccess.require(principal, AdminPermission.USERS_CREATE);
        return present(List.of(accountDirectory.create(kind, displayName, email))).getFirst();
    }

    @Transactional
    public AdminUserResponse setStatus(JwtPrincipal principal, UUID id, String status) {
        Account account = accountDirectory.require(id);
        guardAccountChange(principal, account);
        String normalized = status == null ? "" : status.trim().toLowerCase(Locale.ROOT);
        accountAccess.apply(id, normalized);
        if (!"locked".equals(normalized)) {
            boolean suspended = "suspended".equals(normalized);
            String reason = "Suspendu depuis la console.";
            if ("SHIPPER".equals(account.role())) {
                shipperDirectory.setSuspended(id, suspended, reason);
            }
            if ("PROVIDER".equals(account.role())) {
                providerAccess.setSuspended(id, suspended, reason);
            }
            if ("TRAVELER".equals(account.role())) {
                agencyTravelerRepository.findById(id).ifPresent(traveler -> traveler.setSuspended(suspended));
            }
        }
        return present(List.of(accountDirectory.require(id))).getFirst();
    }

    @Transactional
    public AdminUserResponse changePassword(JwtPrincipal principal, UUID id, String currentPassword, String newPassword) {
        guardAccountChange(principal, accountDirectory.require(id));
        accountDirectory.changePassword(id, currentPassword, newPassword);
        return present(List.of(accountDirectory.require(id))).getFirst();
    }

    @Transactional
    public AdminUserResponse requestReset(JwtPrincipal principal, UUID id) {
        guardAccountChange(principal, accountDirectory.require(id));
        accountDirectory.requestReset(id);
        return present(List.of(accountDirectory.require(id))).getFirst();
    }

    @Transactional
    public AdminUserResponse grantSubscription(JwtPrincipal principal, UUID id, String plan, int units) {
        adminAccess.require(principal, AdminPermission.USERS_UPDATE);
        moneyStepUpService.require(principal);
        Account account = accountDirectory.require(id);
        if (!"PROVIDER".equals(account.role()) || !"Agence".equals(account.linkedLabel())) {
            throw new BadRequestException("Subscription can be granted to an agency.");
        }
        providerBilling.grantFor(id, plan, units);
        return present(List.of(account)).getFirst();
    }

    private void guardAccountChange(JwtPrincipal principal, Account account) {
        if (!"ADMIN".equals(account.role())) {
            adminAccess.require(principal, AdminPermission.USERS_UPDATE);
            return;
        }
        adminAccess.requireSuperAdmin(principal);
        if (account.superAdmin()) {
            throw new ForbiddenException(AdminAccess.SUPER_ADMIN_LOCKED);
        }
    }

    private List<AdminUserResponse> present(List<Account> accounts) {
        List<UUID> providers = accounts.stream()
                .filter(account -> "PROVIDER".equals(account.role()))
                .map(Account::id)
                .toList();
        List<UUID> agencyTravelerIds = accounts.stream()
                .filter(account -> "TRAVELER".equals(account.role()))
                .map(Account::id)
                .toList();
        Map<UUID, String> names = providerNames.namesByUserId(providers);
        Map<UUID, Profile> profiles = profileRepository.findByUserIdIn(providers).stream()
                .collect(Collectors.toMap(Profile::getUserId, Function.identity(), (left, right) -> left));
        Map<UUID, AgencyTraveler> agencyTravelers = agencyTravelerRepository.findAllById(agencyTravelerIds).stream()
                .collect(Collectors.toMap(AgencyTraveler::getId, Function.identity()));
        return accounts.stream()
                .map(account -> toResponse(
                        account,
                        names.get(account.id()),
                        profiles.get(account.id()),
                        agencyTravelers.get(account.id())
                ))
                .toList();
    }

    private static AdminUserResponse toResponse(
            Account account,
            String providerName,
            Profile profile,
            AgencyTraveler agencyTraveler
    ) {
        String displayName = resolveDisplayName(account, providerName, agencyTraveler);
        String linkedLabel = resolveLinkedLabel(account, profile, agencyTraveler);
        UUID profileId = profile != null ? profile.getId() : "SHIPPER".equals(account.role()) ? account.id() : null;
        return new AdminUserResponse(
                account.id(),
                account.email(),
                displayName,
                account.role(),
                linkedLabel,
                account.authStatus(),
                account.loginEnabled(),
                account.emailVerified(),
                account.twoFactorEnabled(),
                account.mustResetPassword(),
                account.lastLoginAt(),
                account.createdAt(),
                account.superAdmin(),
                profileId
        );
    }

    private static String resolveDisplayName(Account account, String providerName, AgencyTraveler agencyTraveler) {
        if (agencyTraveler != null && agencyTraveler.getFullName() != null && !agencyTraveler.getFullName().isBlank()) {
            return agencyTraveler.getFullName().trim();
        }
        if (providerName != null && !providerName.isBlank()) {
            return providerName.trim();
        }
        return account.displayName();
    }

    private static String resolveLinkedLabel(Account account, Profile profile, AgencyTraveler agencyTraveler) {
        if ("TRAVELER".equals(account.role())) {
            return "Voyageur agence";
        }
        if (!"PROVIDER".equals(account.role())) {
            return account.linkedLabel();
        }
        if (profile != null && profile.getKind() != null && profile.getKind().equalsIgnoreCase("TRAVELER")) {
            return "Voyageur pro";
        }
        if ("Voyageur pro".equals(account.linkedLabel())) {
            return account.linkedLabel();
        }
        return "Agence";
    }

}
