package com.agencecolis.identity.web;

import com.agencecolis.identity.service.AdminInviteService;
import com.agencecolis.identity.web.dto.AcceptInviteRequest;
import com.agencecolis.identity.web.dto.AddressRequest;
import com.agencecolis.identity.web.dto.DeviceLogoutRequest;
import com.agencecolis.identity.web.dto.ChangePasswordRequest;
import com.agencecolis.identity.web.dto.LoginRequest;
import com.agencecolis.identity.web.dto.OtpRequest;
import com.agencecolis.identity.web.dto.RefreshTokenRequest;
import com.agencecolis.identity.web.dto.RegisterProviderRequest;
import com.agencecolis.identity.web.dto.RegisterShipperRequest;
import com.agencecolis.identity.web.dto.ResetPasswordRequest;
import com.agencecolis.identity.web.dto.TotpCodeRequest;
import com.agencecolis.identity.web.dto.TravelerOtpLoginRequest;
import com.agencecolis.identity.web.dto.TravelerPasswordResetRequest;
import com.agencecolis.identity.web.dto.TotpLoginRequest;
import com.agencecolis.identity.web.dto.UpdateShipperRequest;
import com.agencecolis.identity.service.AuthService;
import com.agencecolis.identity.service.MoneyStepUpService;
import com.agencecolis.identity.service.PasswordResetService;
import com.agencecolis.identity.service.RefreshTokenService;
import com.agencecolis.identity.service.RegistrationService;
import com.agencecolis.identity.service.ShipperService;
import com.agencecolis.platform.security.SecuritySupport;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequiredArgsConstructor
public class IdentityController {

    private final RegistrationService registrationService;
    private final AuthService authService;
    private final MoneyStepUpService moneyStepUpService;
    private final PasswordResetService passwordResetService;
    private final AdminInviteService adminInviteService;
    private final ShipperService shipperService;

    @PostMapping("/api/auth/register/shipper")
    ResponseEntity<Void> registerShipper(@Valid @RequestBody RegisterShipperRequest request) {
        registrationService.registerShipper(request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PostMapping("/api/auth/register/provider")
    ResponseEntity<Void> registerProvider(@Valid @RequestBody RegisterProviderRequest request) {
        registrationService.registerProvider(request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PostMapping("/api/auth/login")
    LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return LoginResponse.from(authService.login(request));
    }

    @PostMapping("/api/auth/totp")
    TokenResponse completeTotp(@Valid @RequestBody TotpLoginRequest request) {
        return TokenResponse.from(authService.completeTotp(request.mfaToken(), request.code(), request.deviceId()));
    }

    @PostMapping("/api/auth/refresh")
    TokenResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return TokenResponse.from(authService.refresh(request.refreshToken()));
    }

    @PostMapping("/api/auth/logout")
    ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request.refreshToken());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/auth/otp")
    ResponseEntity<Void> requestOtp(@Valid @RequestBody OtpRequest request) {
        passwordResetService.requestOtp(request);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/api/auth/traveler/otp")
    ResponseEntity<Void> requestTravelerLoginCode(@Valid @RequestBody OtpRequest request) {
        passwordResetService.requestTravelerLoginCode(request.email());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/api/auth/traveler/otp/login")
    TokenResponse loginWithTravelerCode(@Valid @RequestBody TravelerOtpLoginRequest request) {
        return TokenResponse.from(passwordResetService.loginWithTravelerCode(request.email(), request.code()));
    }

    @PostMapping("/api/auth/traveler/otp/verify")
    ResponseEntity<Void> verifyTravelerCode(@Valid @RequestBody TravelerOtpLoginRequest request) {
        passwordResetService.verifyTravelerCode(request.email(), request.code());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/auth/traveler/otp/password")
    TokenResponse resetTravelerPassword(@Valid @RequestBody TravelerPasswordResetRequest request) {
        return TokenResponse.from(passwordResetService.resetTravelerPassword(
                request.email(),
                request.code(),
                request.password()
        ));
    }

    @PostMapping("/api/auth/password")
    ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.resetPassword(request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/auth/invites/accept")
    ResponseEntity<Void> acceptInvite(@Valid @RequestBody AcceptInviteRequest request) {
        adminInviteService.accept(request.token(), request.password());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/auth/me")
    AuthService.MeResponse me() {
        return authService.me(SecuritySupport.requireUser());
    }

    @PostMapping("/api/auth/me/totp/setup")
    TotpSetupResponse beginTotp() {
        return new TotpSetupResponse(authService.beginTotp(SecuritySupport.requireUser()));
    }

    @PostMapping("/api/auth/me/totp/confirm")
    ResponseEntity<Void> confirmTotp(@Valid @RequestBody TotpCodeRequest request) {
        authService.confirmTotp(SecuritySupport.requireUser(), request.code());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/auth/me/totp/disable")
    ResponseEntity<Void> disableTotp(@Valid @RequestBody TotpCodeRequest request) {
        authService.disableTotp(SecuritySupport.requireUser(), request.code());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/auth/me/money-confirmation")
    MoneyStepUpService.Status moneyConfirmation() {
        return moneyStepUpService.status(SecuritySupport.requireUser());
    }

    @PostMapping("/api/auth/me/money-confirmation")
    ResponseEntity<Void> confirmMoney(@Valid @RequestBody TotpCodeRequest request) {
        moneyStepUpService.confirm(SecuritySupport.requireUser(), request.code());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/auth/me/logout")
    ResponseEntity<Void> recordLogout(@RequestBody(required = false) @Valid DeviceLogoutRequest request) {
        authService.recordLogout(SecuritySupport.requireUser(), request == null ? null : request.deviceId());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/api/auth/me/password")
    ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(
                SecuritySupport.requireUser(),
                request.currentPassword(),
                request.newPassword()
        );
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/shippers/me")
    ShipperService.ShipperProfileResponse shipperProfile() {
        return shipperService.profile(SecuritySupport.requireUser());
    }

    @PatchMapping("/api/shippers/me")
    ShipperService.ShipperProfileResponse updateShipper(@Valid @RequestBody UpdateShipperRequest request) {
        return shipperService.updateProfile(SecuritySupport.requireUser(), request);
    }

    @PutMapping("/api/shippers/me/address")
    ShipperService.ShipperProfileResponse updateAddress(@Valid @RequestBody AddressRequest request) {
        return shipperService.updateAddress(SecuritySupport.requireUser(), request);
    }

    public record TokenResponse(String accessToken, String refreshToken, Instant expiresAt) {
        static TokenResponse from(RefreshTokenService.IssuedTokens tokens) {
            return new TokenResponse(tokens.accessToken(), tokens.refreshToken(), tokens.expiresAt());
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record LoginResponse(
            String accessToken,
            String refreshToken,
            Instant expiresAt,
            Boolean mfaRequired,
            String mfaToken
    ) {
        static LoginResponse from(AuthService.LoginOutcome outcome) {
            if (outcome.mfaRequired()) {
                return new LoginResponse(null, null, null, true, outcome.mfaToken());
            }
            RefreshTokenService.IssuedTokens tokens = outcome.tokens();
            return new LoginResponse(tokens.accessToken(), tokens.refreshToken(), tokens.expiresAt(), null, null);
        }
    }

    public record TotpSetupResponse(String qrDataUri) {
    }
}
