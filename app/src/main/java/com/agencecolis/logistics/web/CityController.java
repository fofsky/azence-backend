package com.agencecolis.logistics.web;

import com.agencecolis.logistics.service.CityService;
import com.agencecolis.logistics.web.dto.CityResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class CityController {

    private final CityService cityService;

    @GetMapping("/api/cities")
    List<CityResponse> list() {
        return cityService.list();
    }
}
