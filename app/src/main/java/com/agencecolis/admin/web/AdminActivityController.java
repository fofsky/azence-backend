package com.agencecolis.admin.web;

import com.agencecolis.admin.service.AdminActivityService;
import com.agencecolis.admin.web.dto.AdminAuditResponse;
import com.agencecolis.admin.web.dto.AdminRequestResponse;
import com.agencecolis.admin.web.dto.AdminShipmentResponse;
import com.agencecolis.admin.web.dto.AdminTripResponse;
import com.agencecolis.platform.security.SecuritySupport;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AdminActivityController {

    private final AdminActivityService adminActivityService;

    @GetMapping("/api/admin/trips")
    List<AdminTripResponse> trips() {
        return adminActivityService.listTrips(SecuritySupport.requireUser());
    }

    @GetMapping("/api/admin/trips/{id}")
    AdminTripResponse trip(@PathVariable UUID id) {
        return adminActivityService.getTrip(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/admin/trips/{id}/withdraw")
    AdminTripResponse withdraw(@PathVariable UUID id, @Valid @RequestBody WithdrawTripRequest request) {
        return adminActivityService.withdrawTrip(SecuritySupport.requireUser(), id, request.reason());
    }

    public record WithdrawTripRequest(@NotBlank String reason) {
    }

    @GetMapping("/api/admin/requests")
    List<AdminRequestResponse> requests() {
        return adminActivityService.listRequests(SecuritySupport.requireUser());
    }

    @GetMapping("/api/admin/requests/{id}")
    AdminRequestResponse request(@PathVariable UUID id) {
        return adminActivityService.getRequest(SecuritySupport.requireUser(), id);
    }

    @GetMapping("/api/admin/shipments")
    List<AdminShipmentResponse> shipments(@org.springframework.web.bind.annotation.RequestParam(required = false) String ref) {
        return adminActivityService.listShipments(SecuritySupport.requireUser(), ref);
    }

    @GetMapping("/api/admin/shipments/{reference}")
    AdminShipmentResponse shipment(@PathVariable String reference) {
        return adminActivityService.getShipmentByReference(SecuritySupport.requireUser(), reference);
    }

    @GetMapping("/api/admin/audit")
    List<AdminAuditResponse> audit() {
        return adminActivityService.listAudit(SecuritySupport.requireUser());
    }
}