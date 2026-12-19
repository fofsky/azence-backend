package com.agencecolis.logistics.service;

import com.agencecolis.logistics.domain.Trip;
import com.agencecolis.logistics.repo.TripRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TripDepartureCloser {

    private final TripRepository tripRepository;

    @Scheduled(fixedDelay = 900_000)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void closeWithin24Hours() {
        LocalDate lastOpenDay = LocalDate.now().plusDays(1);
        List<Trip> due = tripRepository.findByStatusInAndFlightDateLessThanEqual(
                List.of("published", "paused"),
                lastOpenDay
        );
        for (Trip trip : due) {
            trip.close();
        }
    }
}
