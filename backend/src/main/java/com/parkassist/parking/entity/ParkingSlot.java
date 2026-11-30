package com.parkassist.parking.entity;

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

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(
        name = "parking_slots",
        uniqueConstraints = @UniqueConstraint(name = "uk_slot_area_number", columnNames = {"area_id", "slot_number"}),
        indexes = {
                @Index(name = "idx_slot_status", columnList = "status"),
                @Index(name = "idx_slot_area_status", columnList = "area_id, status"),
                @Index(name = "idx_slot_ev_status", columnList = "supports_ev, status")
        }
)
public class ParkingSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "area_id", nullable = false, updatable = false)
    private ParkingArea area;

    @Column(name = "slot_number", nullable = false, length = 40)
    private String slotNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ParkingSlotStatus status = ParkingSlotStatus.AVAILABLE;

    @Column(name = "blocked_reason", length = 255)
    private String blockedReason;

    @Column(name = "held_until")
    private Instant heldUntil;

    @Column(name = "supports_ev", nullable = false)
    private boolean supportsEv;

    @ElementCollection
    @CollectionTable(name = "slot_vehicle_type_mapping", joinColumns = @JoinColumn(name = "slot_id"), uniqueConstraints = @UniqueConstraint(columnNames = {"slot_id", "vehicle_category"}))
    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_category", nullable = false, length = 24)
    private Set<VehicleCategory> supportedCategories = new HashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "slot_feature_mapping", joinColumns = @JoinColumn(name = "slot_id"), inverseJoinColumns = @JoinColumn(name = "feature_id"), uniqueConstraints = @UniqueConstraint(columnNames = {"slot_id", "feature_id"}))
    private Set<ParkingFeature> features = new HashSet<>();

    @Version
    private long version;

    protected ParkingSlot() {
    }

    public ParkingSlot(ParkingArea area, String slotNumber) {
        this.area = area;
        this.slotNumber = slotNumber;
    }

    public UUID getId() { return id; }
    public ParkingArea getArea() { return area; }
    public String getSlotNumber() { return slotNumber; }
    public ParkingSlotStatus getStatus() { return status; }
    public String getBlockedReason() { return blockedReason; }
    public Instant getHeldUntil() { return heldUntil; }
    public boolean isSupportsEv() { return supportsEv; }
    public Set<VehicleCategory> getSupportedCategories() { return supportedCategories; }
    public Set<ParkingFeature> getFeatures() { return features; }
    public long getVersion() { return version; }

    public void setStatus(ParkingSlotStatus status) { this.status = status; }
    public void setBlockedReason(String blockedReason) { this.blockedReason = blockedReason; }
    public void setHeldUntil(Instant heldUntil) { this.heldUntil = heldUntil; }
    public void setSupportsEv(boolean supportsEv) { this.supportsEv = supportsEv; }

    public void setSupportedCategories(Set<VehicleCategory> categories) {
        supportedCategories.clear();
        supportedCategories.addAll(categories);
    }
}
