package com.parkassist.facility.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "facilities")
public class Facility {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "facility_type", nullable = false, length = 20)
    private FacilityType facilityType;

    @Column(name = "address", columnDefinition = "TEXT")
    private String address;

    @Column(name = "hold_timeout_seconds", nullable = false)
    private Integer holdTimeoutSeconds = 120;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Facility() {
        // Required by JPA
    }

    public Facility(
            String name,
            FacilityType facilityType,
            String address,
            Integer holdTimeoutSeconds
    ) {
        this.name = name;
        this.facilityType = facilityType;
        this.address = address;
        this.holdTimeoutSeconds =
                holdTimeoutSeconds != null ? holdTimeoutSeconds : 120;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public FacilityType getFacilityType() {
        return facilityType;
    }

    public void setFacilityType(FacilityType facilityType) {
        this.facilityType = facilityType;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public Integer getHoldTimeoutSeconds() {
        return holdTimeoutSeconds;
    }

    public void setHoldTimeoutSeconds(Integer holdTimeoutSeconds) {
        this.holdTimeoutSeconds = holdTimeoutSeconds;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}