package com.agencecolis.admin.web;

import com.agencecolis.admin.service.AdminShipperService;
import com.agencecolis.admin.web.dto.AdminShipperResponse;
import com.agencecolis.platform.security.SecuritySupport;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AdminShipperController {

    private final AdminShipperService adminShipperService;

    @GetMapping("/api/admin/shippers")
    List<AdminShipperResponse> list() {
        return adminShipperService.list(SecuritySupport.requireUser());
    }

    @GetMapping("/api/admin/shippers/{id}")
    AdminShipperResponse get(@PathVariable UUID id) {
        return adminShipperService.get(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/admin/shippers/{id}/suspension")
    AdminShipperResponse suspend(@PathVariable UUID id, @Valid @RequestBody SuspensionRequest request) {
        return adminShipperService.setSuspended(
                SecuritySupport.requireUser(),
                id,
                request.suspended(),
                request.reason()
        );
    }

    public record SuspensionRequest(boolean suspended, @Size(max = 500) String reason) {
    }
}
