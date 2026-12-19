package com.agencecolis.logistics.service;

import com.agencecolis.logistics.domain.City;
import com.agencecolis.logistics.repo.CityRepository;
import com.agencecolis.logistics.web.dto.CityResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CityService {

    private final CityRepository cityRepository;

    @Transactional(readOnly = true)
    public List<CityResponse> list() {
        return cityRepository.findAllByActiveTrueOrderBySortOrderAsc().stream()
                .map(CityService::toResponse)
                .toList();
    }

    public static CityResponse toResponse(City city) {
        return new CityResponse(
                city.getId(),
                city.getName(),
                city.getCountry(),
                city.getCountryCode(),
                city.getZone(),
                city.isActive()
        );
    }
}
