package com.agencecolis.identity.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.identity.web.dto.LoginRequest;
import com.agencecolis.identity.domain.AdminTrustedDevice;
import com.agencecolis.identity.domain.Credential;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.AdminTrustedDeviceRepository;
import com.agencecolis.identity.repo.AgencyTravelerRepository;
import com.agencecolis.identity.repo.CredentialRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ConflictException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.InvalidCredentialsException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.error.UnauthorizedException;
import com.agencecolis.platform.identity.ProviderKind;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.platform.security.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final AgencyTravelerRepository travelerRepository;
    private final CredentialRepository credentialRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final TotpService totpService;
    private final JwtTokenProvider jwtTokenProvider;
    private final AdminTrustedDeviceRepository trustedDevices;
    private final AdminAccess adminAccess;
    private final AccountStatusService accountStatusService;

    @Transactional
    public LoginOutcome login(LoginRequest request) {
        String identifier = request.email().trim();
        User user = userRepository.findByEmailIgnoreCase(identifier.toLowerCase())
                .or(() -> travelerRepository.findByLoginIgnoreCase(identifier)
                        .flatMap(traveler -> userRepository.findById(traveler.getId())))
                .orElseThrow(InvalidCredentialsException::new);
        Credential credential = credentialRepository.findById(user.getId())
                .orElseThrow(InvalidCredentialsException::new);
        if (!passwordEncoder.matches(request.password(), credential.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        AccountStatusService.ResolvedAccountStatus accountStatus = accountStatusService.resolve(user);
        if (!accountStatusService.loginAllowed(accountStatus)) {
            throw new ForbiddenException("Account is locked.");
        }
        travelerRepository.findById(user.getId()).ifPresent(traveler -> {
            if (!traveler.allowsMobileLogin()) {
                throw new ForbiddenException("Mobile access disabled.");
            }
        });
        if (AdminTotpPolicy.codeRequired(
                user.getRole(),
                credential.isTotpEnabled(),
                deviceLastLogout(user.getId(), request.deviceId()),
                Instant.now()
        )) {
            return LoginOutcome.mfa(jwtTokenProvider.generateMfaToken(principalOf(user)));
        }
        resetMoneyConfirmation(user.getId(), request.deviceId());
        user.recordLogin(Instant.now());
        return LoginOutcome.tokens(refreshTokenService.issuePair(user));
    }

    @Transactional
    public RefreshTokenService.IssuedTokens completeTotp(String mfaToken, String code, String deviceId) {
        JwtPrincipal pending;
        try {
            pending = jwtTokenProvider.parseMfaToken(mfaToken);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("MFA token is invalid.");
        }
        User user = userRepository.findById(pending.id())
                .orElseThrow(() -> new BadRequestException("MFA token is invalid."));
        if (user.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Admin role required.");
        }
        AccountStatusService.ResolvedAccountStatus accountStatus = accountStatusService.resolve(user);
        if (!accountStatusService.loginAllowed(accountStatus)) {
            throw new ForbiddenException("Account is locked.");
        }
        Credential credential = credentialRepository.findById(user.getId())
                .orElseThrow(() -> new BadRequestException("MFA token is invalid."));
        if (!credential.isTotpEnabled() || !totpService.verify(credential.getTotpSecret(), code)) {
            throw new BadRequestException("Invalid authentication code.");
        }
        rememberDevice(user.getId(), deviceId);
        resetMoneyConfirmation(user.getId(), deviceId);
        user.recordLogin(Instant.now());
        return refreshTokenService.issuePair(user);
    }

    @Transactional
    public String beginTotp(JwtPrincipal principal) {
        requireAdmin(principal);
        Credential credential = credential(principal.id());
        if (credential.isTotpEnabled()) {
            throw new ConflictException("Two-factor authentication is already enabled.");
        }
        String secret = totpService.generateSecret();
        credential.setTotpSecret(secret);
        credential.setTotpEnabled(false);
        return totpService.qrDataUri(secret, principal.email());
    }

    @Transactional
    public void confirmTotp(JwtPrincipal principal, String code) {
        requireAdmin(principal);
        Credential credential = credential(principal.id());
        if (credential.isTotpEnabled()) {
            throw new ConflictException("Two-factor authentication is already enabled.");
        }
        if (!totpService.verify(credential.getTotpSecret(), code)) {
            throw new BadRequestException("Invalid authentication code.");
        }
        credential.setTotpEnabled(true);
    }

    @Transactional
    public void disableTotp(JwtPrincipal principal, String code) {
        requireAdmin(principal);
        Credential credential = credential(principal.id());
        if (!credential.isTotpEnabled()) {
            throw new BadRequestException("Two-factor authentication is not enabled.");
        }
        if (!totpService.verify(credential.getTotpSecret(), code)) {
            throw new BadRequestException("Invalid authentication code.");
        }
        credential.setTotpSecret(null);
        credential.setTotpEnabled(false);
        trustedDevices.deleteByKey_UserId(principal.id());
    }

    @Transactional
    public void recordLogout(JwtPrincipal principal, String rawDeviceId) {
        requireAdmin(principal);
        User user = userRepository.findById(principal.id())
                .orElseThrow(() -> new NotFoundException("Account not found."));
        Instant now = Instant.now();
        user.recordLogout(now);
        String deviceId = AdminDevice.normalize(rawDeviceId);
        if (deviceId == null) {
            return;
        }
        trustedDevices.findById(new AdminTrustedDevice.Key(principal.id(), deviceId))
                .ifPresent(device -> {
                    device.recordLogout(now);
                    device.clearMoneyConfirmation();
                });
    }

    @Transactional
    public RefreshTokenService.IssuedTokens refresh(String refreshToken) {
        return refreshTokenService.refresh(refreshToken);
    }

    @Transactional
    public void logout(String refreshToken) {
        refreshTokenService.revoke(refreshToken);
    }

    @Transactional
    public void changePassword(JwtPrincipal principal, String currentPassword, String newPassword) {
        Credential credential = credentialRepository.findById(principal.id())
                .orElseThrow(() -> new NotFoundException("Account not found."));
        if (!passwordEncoder.matches(currentPassword, credential.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect.");
        }
        if (passwordEncoder.matches(newPassword, credential.getPasswordHash())) {
            throw new BadRequestException("Choose a different password.");
        }
        credential.setPasswordHash(passwordEncoder.encode(newPassword));
        refreshTokenService.revokeAllForUser(principal.id());
    }

    @Transactional(readOnly = true)
    public MeResponse me(JwtPrincipal user) {
        Credential credential = credentialRepository.findById(user.id()).orElse(null);
        boolean totpEnabled = credential != null && credential.isTotpEnabled();
        boolean superAdmin = user.role() == Role.ADMIN && adminAccess.superAdmin(user);
        java.util.List<String> permissions = user.role() == Role.ADMIN ? adminAccess.grantedKeys(user) : java.util.List.of();
        AccountStatusService.ResolvedAccountStatus accountStatus = accountStatusService.resolve(user);
        return new MeResponse(
                user.id(),
                user.email(),
                user.role(),
                user.kind(),
                totpEnabled,
                superAdmin,
                permissions,
                accountStatus.status(),
                accountStatus.suspensionMessage()
        );
    }

    private void resetMoneyConfirmation(UUID userId, String rawDeviceId) {
        String deviceId = AdminDevice.normalize(rawDeviceId);
        if (deviceId == null) {
            return;
        }
        trustedDevices.findById(new AdminTrustedDevice.Key(userId, deviceId))
                .ifPresent(AdminTrustedDevice::clearMoneyConfirmation);
    }

    private Instant deviceLastLogout(UUID userId, String rawDeviceId) {
        String deviceId = AdminDevice.normalize(rawDeviceId);
        if (deviceId == null) {
            return null;
        }
        return trustedDevices.findById(new AdminTrustedDevice.Key(userId, deviceId))
                .map(AdminTrustedDevice::getLastLogoutAt)
                .orElse(null);
    }

    private void rememberDevice(UUID userId, String rawDeviceId) {
        String deviceId = AdminDevice.normalize(rawDeviceId);
        if (deviceId == null) {
            return;
        }
        AdminTrustedDevice.Key key = new AdminTrustedDevice.Key(userId, deviceId);
        if (trustedDevices.existsById(key)) {
            return;
        }
        trustedDevices.save(new AdminTrustedDevice(userId, deviceId));
    }

    private Credential credential(UUID userId) {
        return credentialRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Account not found."));
    }

    private static JwtPrincipal principalOf(User user) {
        return new JwtPrincipal(user.getId(), user.getEmail(), user.getRole(), user.getProviderKind());
    }

    private static void requireAdmin(JwtPrincipal principal) {
        if (principal.role() != Role.ADMIN) {
            throw new ForbiddenException("Admin role required.");
        }
    }

    public record LoginOutcome(RefreshTokenService.IssuedTokens tokens, String mfaToken) {
        public static LoginOutcome tokens(RefreshTokenService.IssuedTokens tokens) {
            return new LoginOutcome(tokens, null);
        }

        public static LoginOutcome mfa(String mfaToken) {
            return new LoginOutcome(null, mfaToken);
        }

        public boolean mfaRequired() {
            return mfaToken != null;
        }
    }

    public record MeResponse(
            UUID id,
            String email,
            Role role,
            ProviderKind kind,
            boolean totpEnabled,
            boolean superAdmin,
            java.util.List<String> permissions,
            String accountStatus,
            String suspensionMessage
    ) {
    }
}
