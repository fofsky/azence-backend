package com.agencecolis.admin.web;

import com.agencecolis.admin.service.AdminTravelerService;
import com.agencecolis.admin.web.dto.AdminTravelerResponse;
import com.agencecolis.platform.security.SecuritySupport;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AdminTravelerController {

    private final AdminTravelerService adminTravelerService;

    @GetMapping("/api/admin/travelers/{id}")
    AdminTravelerResponse get(@PathVariable UUID id) {
        return adminTravelerService.get(SecuritySupport.requireUser(), id);
    }

    @PatchMapping("/api/admin/travelers/{id}/badge-photo")
    AdminTravelerResponse badgePhoto(@PathVariable UUID id, @RequestBody BadgePhotoRequest request) {
        return adminTravelerService.setBadgePhoto(SecuritySupport.requireUser(), id, request.photoKey());
    }

    public record BadgePhotoRequest(String photoKey) {
    }
}
