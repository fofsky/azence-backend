package com.agencecolis.admin.service;

import com.agencecolis.admin.access.AdminAccess;
import com.agencecolis.admin.access.AdminPermission;
import com.agencecolis.logistics.domain.City;
import com.agencecolis.logistics.repo.CityRepository;
import com.agencecolis.logistics.service.CityService;
import com.agencecolis.logistics.web.dto.CityResponse;
import com.agencecolis.platform.error.BadRequestException;
import com.agencecolis.platform.error.ForbiddenException;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AdminCityService {

    private static final Pattern NON_SLUG = Pattern.compile("[^a-z0-9]+");
    private static final Pattern EDGE_DASH = Pattern.compile("(^-|-$)");

    private final CityRepository cityRepository;
    private final AdminAccess adminAccess;

    @Transactional(readOnly = true)
    public List<CityResponse> list(JwtPrincipal principal) {
        adminAccess.require(principal, AdminPermission.CITIES_READ);
        return cityRepository.findAllByOrderBySortOrderAsc().stream()
                .filter(city -> !"europe".equalsIgnoreCase(city.getZone()))
                .map(CityService::toResponse)
                .toList();
    }

    @Transactional
    public CityResponse create(
            JwtPrincipal principal,
            String zone,
            String name,
            String country,
            String countryCode
    ) {
        adminAccess.require(principal, AdminPermission.CITIES_CREATE);
        String normalizedZone = normalizeZone(zone);
        String trimmedName = requireText(name, "City name is required.");
        String trimmedCountry = requireText(country, "Country is required.");
        String code = requireText(countryCode, "Country code is required.").toLowerCase(Locale.ROOT);
        if (!code.matches("[a-z]{2}")) {
            throw new BadRequestException("Invalid country code.");
        }
        if (cityRepository.existsByNameIgnoreCase(trimmedName)) {
            throw new BadRequestException("City already exists.");
        }
        String id = uniqueId(slugify(trimmedName));
        int sortOrder = cityRepository.findAllByOrderBySortOrderAsc().stream()
                .mapToInt(City::getSortOrder)
                .max()
                .orElse(0) + 1;
        City city = new City(id, trimmedName, trimmedCountry, code, normalizedZone, sortOrder);
        cityRepository.save(city);
        return CityService.toResponse(city);
    }

    @Transactional
    public CityResponse setActive(JwtPrincipal principal, String id, boolean active) {
        adminAccess.require(principal, AdminPermission.CITIES_UPDATE);
        City city = cityRepository.findById(id).orElseThrow(() -> new NotFoundException("City not found."));
        if ("europe".equalsIgnoreCase(city.getZone())) {
            throw new BadRequestException("European cities are not managed from the admin console.");
        }
        city.setActive(active);
        return CityService.toResponse(city);
    }

    private static String normalizeZone(String zone) {
        if (zone == null) {
            throw new BadRequestException("Zone is required.");
        }
        return switch (zone.trim().toLowerCase(Locale.ROOT)) {
            case "usa" -> "usa";
            case "afrique", "africa" -> "afrique";
            default -> throw new BadRequestException("Zone must be usa or afrique.");
        };
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException(message);
        }
        return value.trim();
    }

    private String uniqueId(String base) {
        String candidate = base;
        int index = 2;
        while (cityRepository.existsById(candidate)) {
            candidate = base + "-" + index;
            index++;
        }
        return candidate;
    }

    private static String slugify(String input) {
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
        String slug = EDGE_DASH.matcher(NON_SLUG.matcher(normalized).replaceAll("-")).replaceAll("");
        if (slug.isBlank()) {
            throw new BadRequestException("City name is invalid.");
        }
        return slug.length() > 40 ? slug.substring(0, 40) : slug;
    }

}