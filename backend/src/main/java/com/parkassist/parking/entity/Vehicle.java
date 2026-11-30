package com.parkassist.parking.entity;

import com.parkassist.facility.entity.Facility;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.FetchType;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "vehicles")
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false, updatable = false)
    private Facility facility;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_category", nullable = false, length = 24)
    private VehicleCategory category;

    @Column(name = "is_ev", nullable = false)
    private boolean electric;

    @Column(name = "license_plate", length = 20)
    private String licensePlate;

    protected Vehicle() {
    }

    public Vehicle(Facility facility, VehicleCategory category, boolean electric, String licensePlate) {
        this.facility = facility;
        this.category = category;
        this.electric = electric;
        this.licensePlate = licensePlate;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public VehicleCategory getCategory() { return category; }
    public boolean isElectric() { return electric; }
    public String getLicensePlate() { return licensePlate; }
}
