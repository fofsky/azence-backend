package com.agencecolis.logistics.web;

import com.agencecolis.logistics.service.HandoverService;
import com.agencecolis.logistics.service.HandoverService.ConfirmRequest;
import com.agencecolis.logistics.service.HandoverService.HandoverStats;
import com.agencecolis.logistics.service.HandoverService.HandoverView;
import com.agencecolis.platform.security.SecuritySupport;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class HandoverController {

    private final HandoverService handovers;

    @GetMapping("/api/agency/handovers")
    List<HandoverView> list() {
        return handovers.list(SecuritySupport.requireUser());
    }

    @GetMapping("/api/agency/handovers/stats")
    HandoverStats stats() {
        return handovers.stats(SecuritySupport.requireUser());
    }

    @GetMapping("/api/agency/handovers/lookup")
    ResponseEntity<HandoverView> lookup(@RequestParam String code) {
        return handovers.lookup(SecuritySupport.requireUser(), code)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/api/agency/handovers/confirm")
    HandoverView confirm(@RequestBody ConfirmRequest request) {
        return handovers.confirm(SecuritySupport.requireUser(), request);
    }

    @PostMapping("/api/traveler/handovers/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirmForTraveler(@RequestBody ConfirmRequest request) {
        handovers.confirmForTraveler(SecuritySupport.requireUser(), request);
    }
}
