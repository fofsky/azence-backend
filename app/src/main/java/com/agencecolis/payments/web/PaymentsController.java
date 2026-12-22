package com.agencecolis.payments.web;

import com.agencecolis.payments.service.BillingService;
import com.agencecolis.payments.service.ChargeService;
import com.agencecolis.payments.service.ConnectService;
import com.agencecolis.payments.service.PlanCatalogService;
import com.agencecolis.payments.service.StripePublicConfigService;
import com.agencecolis.payments.service.WebhookService;
import com.agencecolis.payments.web.dto.BillingHistoryItemResponse;
import com.agencecolis.payments.web.dto.ChargeRequest;
import com.agencecolis.payments.web.dto.ChargeResponse;
import com.agencecolis.payments.web.dto.CheckoutSessionResponse;
import com.agencecolis.payments.web.dto.ConnectLinkResponse;
import com.agencecolis.payments.web.dto.ConnectStatusResponse;
import com.agencecolis.payments.web.dto.PlanRequest;
import com.agencecolis.payments.web.dto.PlanResponse;
import com.agencecolis.payments.web.dto.PortalSessionResponse;
import com.agencecolis.payments.web.dto.RevenueResponse;
import com.agencecolis.payments.web.dto.StripePublicConfigResponse;
import com.agencecolis.payments.web.dto.SubscriptionResponse;
import com.agencecolis.payments.web.dto.UpdatePlansRequest;
import com.agencecolis.platform.security.SecuritySupport;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class PaymentsController {

    private final BillingService billingService;
    private final PlanCatalogService planCatalogService;
    private final ConnectService connectService;
    private final ChargeService chargeService;
    private final WebhookService webhookService;

    private final StripePublicConfigService stripePublicConfigService;

    @GetMapping("/api/billing/stripe-config")
    StripePublicConfigResponse stripeConfig() {
        return stripePublicConfigService.get();
    }
    @GetMapping("/api/billing/plans")
    List<PlanResponse> plans() {
        return billingService.plans();
    }

    @PutMapping("/api/billing/plans")
    List<PlanResponse> updatePlans(@Valid @RequestBody UpdatePlansRequest request) {
        return planCatalogService.update(SecuritySupport.requireUser(), request);
    }

    @PostMapping("/api/billing/checkout-sessions")
    CheckoutSessionResponse checkout(@Valid @RequestBody PlanRequest request) {
        return billingService.createCheckout(SecuritySupport.requireUser(), request.plan(), request.promoCode());
    }

    @PostMapping("/api/billing/portal-sessions")
    PortalSessionResponse portal() {
        return billingService.createPortal(SecuritySupport.requireUser());
    }

    @GetMapping("/api/billing/subscription")
    SubscriptionResponse subscription() {
        return billingService.subscription(SecuritySupport.requireUser());
    }

    @GetMapping("/api/billing/history")
    List<BillingHistoryItemResponse> history() {
        return billingService.history(SecuritySupport.requireUser());
    }

    @PostMapping("/api/connect/account-links")
    ConnectLinkResponse connectLink(HttpServletRequest request) {
        return connectService.createAccountLink(SecuritySupport.requireUser(), request.getHeader("Origin"));
    }

    @GetMapping("/api/connect/status")
    ConnectStatusResponse connectStatus() {
        return connectService.status(SecuritySupport.requireUser());
    }

    @PostMapping("/api/charges")
    ChargeResponse charge(@Valid @RequestBody ChargeRequest request) {
        return chargeService.createCharge(SecuritySupport.requireUser(), request);
    }

    @GetMapping("/api/revenues")
    RevenueResponse revenues() {
        return chargeService.revenues(SecuritySupport.requireUser());
    }

    @PostMapping("/api/stripe/webhook")
    ResponseEntity<Void> webhook(@RequestBody String payload, HttpServletRequest request) {
        webhookService.handle(payload, request.getHeader("Stripe-Signature"));
        return ResponseEntity.ok().build();
    }
}
