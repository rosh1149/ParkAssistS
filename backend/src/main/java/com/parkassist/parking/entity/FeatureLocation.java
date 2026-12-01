package com.parkassist.parking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * One physical point where a facility feature exists, e.g. a specific EV charger or camera.
 * A feature can have many locations.
 */
@Entity
@Table(name = "feature_locations", indexes = @Index(name = "idx_feature_location_feature", columnList = "feature_id"))
public class FeatureLocation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "feature_id", nullable = false, updatable = false)
    private ParkingFeature feature;

    /** Optional parking area the point belongs to. Cleared if the area is deleted. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "area_id")
    private ParkingArea area;

    /** Point identifier, e.g. charger "EV-03" or camera "CAM-B2". */
    @Column(name = "identifier", length = 40)
    private String identifier;

    @Column(name = "floor_level", length = 40)
    private String floorLevel;

    @Column(name = "zone", length = 60)
    private String zone;

    @Column(name = "slot_reference", length = 60)
    private String slotReference;

    @Column(name = "description", length = 255)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private FeatureLocationStatus status = FeatureLocationStatus.AVAILABLE;

    @Column(name = "attributes_json", columnDefinition = "TEXT")
    private String attributesJson;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected FeatureLocation() {
    }

    public FeatureLocation(ParkingFeature feature) {
        this.feature = feature;
    }

    public UUID getId() { return id; }
    public ParkingFeature getFeature() { return feature; }
    public ParkingArea getArea() { return area; }
    public String getIdentifier() { return identifier; }
    public String getFloorLevel() { return floorLevel; }
    public String getZone() { return zone; }
    public String getSlotReference() { return slotReference; }
    public String getDescription() { return description; }
    public FeatureLocationStatus getStatus() { return status; }
    public String getAttributesJson() { return attributesJson; }
    public int getSortOrder() { return sortOrder; }

    public void configure(ParkingArea area, String identifier, String floorLevel, String zone, String slotReference,
                          String description, FeatureLocationStatus status, String attributesJson, int sortOrder) {
        this.area = area;
        this.identifier = identifier;
        this.floorLevel = floorLevel;
        this.zone = zone;
        this.slotReference = slotReference;
        this.description = description;
        this.status = status == null ? FeatureLocationStatus.AVAILABLE : status;
        this.attributesJson = attributesJson;
        this.sortOrder = sortOrder;
    }

    public void detachArea() {
        this.area = null;
    }

    /** Short human-readable position, e.g. "EV-03 · Level 1 · Zone B · near slot B-12". */
    public String describePosition() {
        StringBuilder text = new StringBuilder();
        append(text, identifier);
        append(text, area == null ? null : area.getName());
        append(text, floorLevel);
        append(text, zone);
        append(text, slotReference == null ? null : "near " + slotReference);
        append(text, description);
        return text.toString();
    }

    private static void append(StringBuilder text, String part) {
        if (part == null || part.isBlank()) return;
        if (!text.isEmpty()) text.append(" · ");
        text.append(part);
    }
}
