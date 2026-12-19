package com.agencecolis.logistics.web;

import com.agencecolis.logistics.service.ShipmentDisputeService;
import com.agencecolis.logistics.service.ShipmentDisputeService.AgencyDisputeView;
import com.agencecolis.logistics.service.ShipmentDisputeService.ShipmentDisputeView;
import com.agencecolis.platform.security.SecuritySupport;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class ShipmentDisputeController {

    private final ShipmentDisputeService disputes;

    @PostMapping("/api/shipments/{id}/disputes")
    ShipmentDisputeView submit(@PathVariable UUID id, @RequestBody SubmitRequest body) {
        return disputes.submit(SecuritySupport.requireUser(), id, body.reason(), body.explanation());
    }

    @GetMapping("/api/shipments/{id}/disputes")
    ResponseEntity<ShipmentDisputeView> current(@PathVariable UUID id) {
        return disputes.forShipment(SecuritySupport.requireUser(), id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/api/agency/disputes")
    List<AgencyDisputeView> list(@RequestParam(required = false) String ref) {
        return disputes.listForAgency(SecuritySupport.requireUser(), ref);
    }

    @PostMapping("/api/agency/disputes/{id}/review")
    AgencyDisputeView review(@PathVariable UUID id) {
        return disputes.markInReview(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/agency/disputes/{id}/close")
    AgencyDisputeView close(@PathVariable UUID id, @RequestBody CloseRequest body) {
        return disputes.close(SecuritySupport.requireUser(), id, body.motif());
    }

    @PostMapping("/api/agency/disputes/{id}/refund")
    AgencyDisputeView refund(@PathVariable UUID id, @RequestBody RefundRequest body) {
        return disputes.refund(SecuritySupport.requireUser(), id, body.amountCents());
    }

    public record SubmitRequest(String reason, String explanation) {
    }

    public record CloseRequest(String motif) {
    }

    public record RefundRequest(long amountCents) {
    }
}
