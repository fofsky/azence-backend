package com.agencecolis.logistics.repo;

import com.agencecolis.logistics.domain.City;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CityRepository extends JpaRepository<City, String> {

    List<City> findAllByOrderBySortOrderAsc();

    List<City> findAllByActiveTrueOrderBySortOrderAsc();

    Optional<City> findByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCase(String name);
}
