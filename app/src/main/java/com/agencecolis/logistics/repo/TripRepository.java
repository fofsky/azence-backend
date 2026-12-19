package com.agencecolis.logistics.repo;

import com.agencecolis.logistics.domain.Trip;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TripRepository extends JpaRepository<Trip, UUID>, JpaSpecificationExecutor<Trip> {

    List<Trip> findByProviderIdOrderByFlightDateAsc(UUID providerId);

    List<Trip> findByStatus(String status);

    List<Trip> findByStatusInAndFlightDateLessThanEqual(Collection<String> statuses, LocalDate flightDate);

    Optional<Trip> findByTripCode(UUID tripCode);

    @Query(value = """
            select * from logistics.trips
            where replace(lower(cast(trip_code as text)), '-', '') like concat(:prefix, '%')
            """, nativeQuery = true)
    List<Trip> findByTripCodePrefix(@Param("prefix") String prefix);

    @Modifying
    @Query("update Trip t set t.providerVerified = :verified where t.providerId = :providerId")
    int updateVerifiedByProviderId(@Param("providerId") UUID providerId, @Param("verified") boolean verified);
}
