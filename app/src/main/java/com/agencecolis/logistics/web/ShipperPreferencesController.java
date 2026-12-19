package com.agencecolis.logistics.web;

import com.agencecolis.logistics.service.ShipperBlockService;
import com.agencecolis.logistics.web.dto.BlockedProviderResponse;
import com.agencecolis.platform.security.SecuritySupport;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class ShipperPreferencesController {

    private final ShipperBlockService shipperBlockService;

    @GetMapping("/api/me/blocked-providers")
    List<BlockedProviderResponse> blockedProviders() {
        return shipperBlockService.list(SecuritySupport.requireUser());
    }

    @PutMapping("/api/me/blocked-providers/{providerUserId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void block(@PathVariable UUID providerUserId) {
        shipperBlockService.block(SecuritySupport.requireUser(), providerUserId);
    }

    @DeleteMapping("/api/me/blocked-providers/{providerUserId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unblock(@PathVariable UUID providerUserId) {
        shipperBlockService.unblock(SecuritySupport.requireUser(), providerUserId);
    }
}