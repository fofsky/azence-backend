package com.agencecolis.identity.web;

import com.agencecolis.identity.service.AgencyTravelerService;
import com.agencecolis.identity.service.AgencyTravelerService.BadgePhotoRequest;
import com.agencecolis.identity.service.AgencyTravelerService.CreatedTraveler;
import com.agencecolis.identity.service.AgencyTravelerService.EnabledRequest;
import com.agencecolis.identity.service.AgencyTravelerService.GeneratedPassword;
import com.agencecolis.identity.service.AgencyTravelerService.SuspendedRequest;
import com.agencecolis.identity.service.AgencyTravelerService.TravelerResponse;
import com.agencecolis.identity.service.AgencyTravelerService.TravelerWrite;
import com.agencecolis.platform.security.SecuritySupport;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AgencyTravelerController {

    private final AgencyTravelerService travelers;

    @GetMapping("/api/agency/travelers")
    List<TravelerResponse> list() {
        return travelers.list(SecuritySupport.requireUser());
    }

    @PostMapping("/api/agency/travelers")
    ResponseEntity<CreatedTraveler> create(@RequestBody TravelerWrite request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(travelers.create(SecuritySupport.requireUser(), request));
    }

    @PatchMapping("/api/agency/travelers/{id}")
    TravelerResponse update(@PathVariable UUID id, @RequestBody TravelerWrite request) {
        return travelers.update(SecuritySupport.requireUser(), id, request);
    }

    @PatchMapping("/api/agency/travelers/{id}/badge-photo")
    TravelerResponse badgePhoto(@PathVariable UUID id, @RequestBody BadgePhotoRequest request) {
        return travelers.setBadgePhoto(SecuritySupport.requireUser(), id, request.photoKey());
    }

    @PostMapping("/api/agency/travelers/{id}/password")
    GeneratedPassword resetPassword(@PathVariable UUID id) {
        return travelers.resetPassword(SecuritySupport.requireUser(), id);
    }

    @PatchMapping("/api/agency/travelers/{id}/mobile-access")
    TravelerResponse mobileAccess(@PathVariable UUID id, @RequestBody EnabledRequest request) {
        return travelers.setMobileAccess(SecuritySupport.requireUser(), id, request.enabled());
    }

    @PatchMapping("/api/agency/travelers/{id}/handover")
    TravelerResponse handover(@PathVariable UUID id, @RequestBody EnabledRequest request) {
        return travelers.setHandoverPermission(SecuritySupport.requireUser(), id, request.enabled());
    }

    @PatchMapping("/api/agency/travelers/{id}/suspension")
    TravelerResponse suspension(@PathVariable UUID id, @RequestBody SuspendedRequest request) {
        return travelers.setSuspended(SecuritySupport.requireUser(), id, request.suspended());
    }

    @DeleteMapping("/api/agency/travelers/{id}")
    ResponseEntity<Void> delete(@PathVariable UUID id) {
        travelers.delete(SecuritySupport.requireUser(), id);
        return ResponseEntity.noContent().build();
    }
}
