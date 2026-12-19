package com.agencecolis.provider.web;

import com.agencecolis.platform.security.SecuritySupport;
import com.agencecolis.provider.service.AdminProviderService;
import com.agencecolis.provider.web.dto.AdminProviderResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AdminProviderController {

    private final AdminProviderService adminProviderService;

    @GetMapping("/api/admin/providers")
    List<AdminProviderResponse> list() {
        return adminProviderService.list(SecuritySupport.requireUser());
    }

    @GetMapping("/api/admin/providers/{id}")
    AdminProviderResponse get(@PathVariable UUID id) {
        return adminProviderService.get(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/admin/providers/{id}/verification")
    AdminProviderResponse decide(@PathVariable UUID id, @Valid @RequestBody DecisionRequest request) {
        return adminProviderService.decide(
                SecuritySupport.requireUser(),
                id,
                request.status(),
                request.rejectionReason()
        );
    }

    @PostMapping("/api/admin/providers/{id}/suspension")
    AdminProviderResponse suspend(@PathVariable UUID id, @Valid @RequestBody SuspensionRequest request) {
        return adminProviderService.setSuspended(
                SecuritySupport.requireUser(),
                id,
                request.suspended(),
                request.reason()
        );
    }

    @PostMapping("/api/admin/providers/{id}/subscriptions")
    AdminProviderResponse grant(@PathVariable UUID id, @Valid @RequestBody GrantRequest request) {
        return adminProviderService.grant(
                SecuritySupport.requireUser(),
                id,
                request.plan(),
                request.startedOn(),
                request.endedOn()
        );
    }

    @GetMapping("/api/admin/providers/{id}/subscriptions/{subscriptionId}/payment-card")
    com.agencecolis.payments.web.dto.PaymentCardResponse subscriptionPaymentCard(
            @PathVariable UUID id,
            @PathVariable UUID subscriptionId
    ) {
        return adminProviderService.subscriptionPaymentCard(
                SecuritySupport.requireUser(),
                id,
                subscriptionId
        );
    }

    @PostMapping("/api/admin/providers/{id}/subscriptions/refund")
    AdminProviderResponse refund(@PathVariable UUID id, @Valid @RequestBody StripeRefundRequest request) {
        return adminProviderService.refund(
                SecuritySupport.requireUser(),
                id,
                request.subscriptionId()
        );
    }

    @PostMapping("/api/admin/providers/{id}/subscriptions/cancel-grants")
    AdminProviderResponse cancelGrants(@PathVariable UUID id, @Valid @RequestBody CancelGrantsRequest request) {
        return adminProviderService.cancelGrants(
                SecuritySupport.requireUser(),
                id,
                request.ids()
        );
    }

    public record DecisionRequest(
            @NotBlank String status,
            @Size(max = 500) String rejectionReason
    ) {
    }

    public record SuspensionRequest(
            boolean suspended,
            @Size(max = 500) String reason
    ) {
    }

    public record GrantRequest(
            @NotBlank String plan,
            @NotNull LocalDate startedOn,
            @NotNull LocalDate endedOn
    ) {
    }

    public record StripeRefundRequest(
            @NotNull UUID subscriptionId
    ) {
    }

    public record CancelGrantsRequest(
            @NotEmpty List<UUID> ids
    ) {
    }
}
