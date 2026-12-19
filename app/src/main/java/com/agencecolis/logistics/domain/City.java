package com.agencecolis.logistics.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "cities", schema = "logistics")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class City {

    @Id
    @Column(length = 40)
    private String id;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false, length = 80)
    private String country;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(nullable = false, length = 16)
    private String zone;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active = true;

    public City(
            String id,
            String name,
            String country,
            String countryCode,
            String zone,
            int sortOrder
    ) {
        this.id = id;
        this.name = name;
        this.country = country;
        this.countryCode = countryCode;
        this.zone = zone;
        this.sortOrder = sortOrder;
        this.active = true;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
