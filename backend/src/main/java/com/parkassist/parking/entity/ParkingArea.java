package com.parkassist.parking.entity;

import com.parkassist.facility.entity.Facility;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "parking_areas", indexes = {
        @Index(name = "idx_area_facility_status", columnList = "facility_id, status")
})
public class ParkingArea {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false, updatable = false)
    private Facility facility;

    @Column(nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "area_type", nullable = false, length = 24)
    private ParkingAreaType areaType;

    @Column(name = "max_capacity")
    private Integer maxCapacity;

    @Column(name = "current_occupancy", nullable = false)
    private int currentOccupancy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ParkingAreaStatus status = ParkingAreaStatus.AVAILABLE;

    @Column(name = "supports_ev", nullable = false)
    private boolean supportsEv;

    @ElementCollection
    @CollectionTable(name = "area_vehicle_type_mapping", joinColumns = @JoinColumn(name = "area_id"), uniqueConstraints = @UniqueConstraint(columnNames = {"area_id", "vehicle_category"}))
    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_category", nullable = false, length = 24)
    private Set<VehicleCategory> supportedCategories = new HashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "area_feature_mapping", joinColumns = @JoinColumn(name = "area_id"), inverseJoinColumns = @JoinColumn(name = "feature_id"), uniqueConstraints = @UniqueConstraint(columnNames = {"area_id", "feature_id"}))
    private Set<ParkingFeature> features = new HashSet<>();

    @Version
    private long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ParkingArea() {
    }

    public ParkingArea(Facility facility, String name, ParkingAreaType areaType, Integer maxCapacity) {
        this.facility = facility;
        this.name = name;
        this.areaType = areaType;
        this.maxCapacity = maxCapacity;
        if (areaType == ParkingAreaType.CAPACITY_BASED && (maxCapacity == null || maxCapacity <= 0)) {
            throw new IllegalArgumentException("Capacity-based areas require a positive maximum capacity");
        }
        if (areaType == ParkingAreaType.SLOT_BASED && maxCapacity != null) {
            throw new IllegalArgumentException("Slot-based areas cannot define capacity");
        }
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public String getName() { return name; }
    public ParkingAreaType getAreaType() { return areaType; }
    public Integer getMaxCapacity() { return maxCapacity; }
    public int getCurrentOccupancy() { return currentOccupancy; }
    public ParkingAreaStatus getStatus() { return status; }
    public boolean isSupportsEv() { return supportsEv; }
    public Set<VehicleCategory> getSupportedCategories() { return supportedCategories; }
    public Set<ParkingFeature> getFeatures() { return features; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }

    public void setName(String name) { this.name = name; }
    public void setStatus(ParkingAreaStatus status) { this.status = status; }
    public void setSupportsEv(boolean supportsEv) { this.supportsEv = supportsEv; }

    public void configureCapacity(Integer maxCapacity) {
        if (areaType == ParkingAreaType.CAPACITY_BASED && (maxCapacity == null || maxCapacity <= 0 || currentOccupancy > maxCapacity)) {
            throw new IllegalArgumentException("Capacity must be positive and cannot be below current occupancy");
        }
        if (areaType == ParkingAreaType.SLOT_BASED && maxCapacity != null) {
            throw new IllegalArgumentException("Slot-based areas cannot define capacity");
        }
        this.maxCapacity = maxCapacity;
    }

    public void setSupportedCategories(Set<VehicleCategory> categories) {
        supportedCategories.clear();
        supportedCategories.addAll(categories);
    }

    public void reserveCapacity() {
        if (areaType != ParkingAreaType.CAPACITY_BASED || maxCapacity == null || currentOccupancy >= maxCapacity || status == ParkingAreaStatus.BLOCKED) {
            throw new IllegalStateException("Parking area has no available capacity");
        }
        currentOccupancy++;
        if (currentOccupancy == maxCapacity) status = ParkingAreaStatus.FULL;
    }

    public void releaseCapacity() {
        if (areaType != ParkingAreaType.CAPACITY_BASED || currentOccupancy <= 0) {
            throw new IllegalStateException("Parking area occupancy cannot be decremented");
        }
        currentOccupancy--;
        if (status == ParkingAreaStatus.FULL) status = ParkingAreaStatus.AVAILABLE;
    }
}
