package com.agencecolis.logistics.web;

import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.service.TripService;
import com.agencecolis.logistics.service.TripService.TravelerScanParcel;
import com.agencecolis.platform.security.SecuritySupport;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class TravelerTripController {

    private final TripService tripService;

    @GetMapping("/api/traveler/trips/lookup")
    TravelerTripLookupResponse lookup(@RequestParam String code) {
        Trip trip = tripService.findRegisteredByScan(SecuritySupport.requireUser(), code);
        List<TravelerScanParcel> parcels = tripService.parcelsForTrip(trip);
        return new TravelerTripLookupResponse(
                trip.getTripCode(),
                trip.getDepartureCity(),
                trip.getDestinationCity(),
                trip.getDepositAddress(),
                trip.getStatus(),
                parcels
        );
    }

    @PostMapping("/api/traveler/trips/arrival")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void arrive(@RequestParam String code) {
        tripService.markArrivedForTraveler(SecuritySupport.requireUser(), code);
    }

    public record TravelerTripLookupResponse(
            UUID tripCode,
            String departureCity,
            String destinationCity,
            String depositAddress,
            String status,
            List<TravelerScanParcel> parcels
    ) {
    }
}
