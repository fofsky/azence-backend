package com.agencecolis.admin.web;

import com.agencecolis.admin.service.AdminCityService;
import com.agencecolis.logistics.web.dto.CityResponse;
import com.agencecolis.platform.security.SecuritySupport;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class AdminCityController {

    private final AdminCityService adminCityService;

    @GetMapping("/api/admin/cities")
    List<CityResponse> list() {
        return adminCityService.list(SecuritySupport.requireUser());
    }

    @PostMapping("/api/admin/cities")
    CityResponse create(@Valid @RequestBody CreateCityRequest request) {
        return adminCityService.create(
                SecuritySupport.requireUser(),
                request.zone(),
                request.name(),
                request.country(),
                request.countryCode()
        );
    }

    @PatchMapping("/api/admin/cities/{id}")
    CityResponse setActive(@PathVariable String id, @Valid @RequestBody PatchCityRequest request) {
        return adminCityService.setActive(SecuritySupport.requireUser(), id, request.active());
    }

    public record CreateCityRequest(
            @NotBlank String zone,
            @NotBlank String name,
            @NotBlank String country,
            @NotBlank String countryCode
    ) {
    }

    public record PatchCityRequest(@NotNull Boolean active) {
    }
}