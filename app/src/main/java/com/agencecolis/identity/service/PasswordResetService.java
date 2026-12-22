package com.agencecolis.identity.service;

import com.agencecolis.identity.web.dto.OtpRequest;
import com.agencecolis.identity.web.dto.ResetPasswordRequest;
import com.agencecolis.identity.domain.Credential;
import com.agencecolis.identity.domain.OtpChallenge;
import com.agencecolis.identity.domain.ShipperProfile;
import com.agencecolis.identity.domain.User;
import com.agencecolis.identity.repo.ShipperProfileRepository;
import com.agencecolis.identity.messaging.IdentityEventPublisher;
import com.agencecolis.platform.messaging.IdentityEvents;
import com.agencecolis.identity.repo.AgencyTravelerRepository;
import com.agencecolis.identity.repo.CredentialRepository;
import com.agencecolis.identity.repo.OtpChallengeRepository;
import com.agencecolis.identity.repo.UserRepository;
import com.agencecolis.identity.security.TokenHasher;
import com.agencecolis.platform.messaging.OtpEmailPurpose;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private final UserRepository userRepository;
    private final ShipperProfileRepository shipperProfileRepository;
    private final AgencyTravelerRepository travelerRepository;
    private final AccountStatusService accountStatusService;
    private final CredentialRepository credentialRepository;
    private final OtpChallengeRepository otpChallengeRepository;
    private final TokenHasher tokenHasher;
    private final PasswordEncoder passwordEncoder;
    private final IdentityEventPublisher eventPublisher;
    private final RefreshTokenService refreshTokenService;

    @Value("${agence.identity.otp-ttl:PT10M}")
    private Duration otpTtl;

    private final SecureRandom secureRandom = new SecureRandom();

    @Transactional
    public void requestOtp(OtpRequest request) {
        userRepository.findByEmailIgnoreCase(request.email().trim().toLowerCase())
                .ifPresent(user -> issueCode(user, OtpEmailPurpose.PASSWORD_RESET));
    }

    @Transactional
    public void requestAdminReset(UUID userId) {
        userRepository.findById(userId).ifPresent(user -> issueCode(user, OtpEmailPurpose.ADMIN_RESET));
    }

    @Transactional
    public void requestTravelerLoginCode(String email) {
        User user = travelerByEmail(email);
        assertTravelerCanSignIn(user);
        issueCode(user, OtpEmailPurpose.TRAVELER_LOGIN);
    }

    @Transactional
    public RefreshTokenService.IssuedTokens loginWithTravelerCode(String email, String code) {
        User user = travelerByEmail(email);
        assertTravelerCanSignIn(user);
        OtpChallenge challenge = activeChallenge(user, code);
        challenge.consume(Instant.now());
        user.recordLogin(Instant.now());
        return refreshTokenService.issuePair(user);
    }

    @Transactional(readOnly = true)
    public void verifyTravelerCode(String email, String code) {
        User user = travelerByEmail(email);
        assertTravelerCanSignIn(user);
        activeChallenge(user, code);
    }

    @Transactional
    public RefreshTokenService.IssuedTokens resetTravelerPassword(String email, String code, String password) {
        User user = travelerByEmail(email);
        assertTravelerCanSignIn(user);
        OtpChallenge challenge = activeChallenge(user, code);
        Credential credential = credentialRepository.findById(user.getId())
                .orElseThrow(() -> new BadRequestException("Invalid or expired code."));
        credential.setPasswordHash(passwordEncoder.encode(password));
        Instant now = Instant.now();
        challenge.consume(now);
        refreshTokenService.revokeAllForUser(user.getId());
        user.recordLogin(now);
        return refreshTokenService.issuePair(user);
    }

    private OtpChallenge activeChallenge(User user, String code) {
        return otpChallengeRepository
                .findByUserIdAndCodeHashAndConsumedAtIsNull(user.getId(), tokenHasher.hash(code.trim()))
                .filter(item -> item.isActive(Instant.now()))
                .orElseThrow(() -> new BadRequestException("Invalid or expired code."));
    }

    private User travelerByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(email.trim().toLowerCase())
                .filter(user -> user.getRole() == Role.TRAVELER)
                .orElseThrow(() -> new NotFoundException("No traveler account uses this email."));
    }

    private void assertTravelerCanSignIn(User user) {
        AccountStatusService.ResolvedAccountStatus accountStatus = accountStatusService.resolve(user);
        if (!accountStatusService.loginAllowed(accountStatus)) {
            throw new ForbiddenException("Account is locked.");
        }
        travelerRepository.findById(user.getId()).ifPresent(traveler -> {
            if (!traveler.allowsMobileLogin()) {
                throw new ForbiddenException("Mobile access disabled.");
            }
        });
    }

    private void issueCode(User user, String purpose) {
        String code = String.format("%06d", secureRandom.nextInt(1_000_000));
        UUID challengeId = UUID.randomUUID();
        OtpChallenge challenge = new OtpChallenge(
                challengeId,
                user.getId(),
                tokenHasher.hash(code),
                Instant.now().plus(otpTtl)
        );
        otpChallengeRepository.save(challenge);
        eventPublisher.passwordResetRequested(new IdentityEvents.PasswordResetRequested(
                user.getId(),
                user.getEmail(),
                code,
                challengeId,
                purpose,
                resolveFirstName(user)
        ));
    }

    private String resolveFirstName(User user) {
        return shipperProfileRepository.findById(user.getId())
                .map(ShipperProfile::getFirstName)
                .filter(name -> name != null && !name.isBlank())
                .orElse(user.getDisplayName());
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        Instant now = Instant.now();
        OtpChallenge challenge = otpChallengeRepository.findByCodeHashAndConsumedAtIsNull(tokenHasher.hash(request.code()))
                .filter(c -> c.isActive(now))
                .orElseThrow(() -> new BadRequestException("Invalid or expired code."));
        User user = userRepository.findById(challenge.getUserId())
                .orElseThrow(() -> new BadRequestException("Invalid or expired code."));
        Credential credential = credentialRepository.findById(user.getId())
                .orElseThrow(() -> new BadRequestException("Invalid or expired code."));
        credential.setPasswordHash(passwordEncoder.encode(request.password()));
        challenge.consume(now);
        refreshTokenService.revokeAllForUser(user.getId());
    }
}
