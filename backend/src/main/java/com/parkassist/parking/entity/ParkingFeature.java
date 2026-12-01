package com.parkassist.parking.entity;

import com.parkassist.facility.entity.Facility;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.UUID;

@Entity
@Table(name = "parking_features", uniqueConstraints = @UniqueConstraint(name = "uk_feature_facility_name", columnNames = {"facility_id", "feature_name"}))
public class ParkingFeature {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false, updatable = false)
    private Facility facility;

    @Column(name = "feature_name", nullable = false, length = 80)
    private String featureName;

    /** Null for features created before categories existed; treated as OTHER. */
    @Enumerated(EnumType.STRING)
    @Column(name = "category", length = 32)
    private FeatureCategory category;

    @Column(name = "description", length = 500)
    private String description;

    /** Null for legacy rows; treated as ACTIVE. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16)
    private FeatureStatus status;

    /** Category-specific configuration as a JSON object. */
    @Column(name = "attributes_json", columnDefinition = "TEXT")
    private String attributesJson;

    @org.hibernate.annotations.UpdateTimestamp
    @Column(name = "updated_at")
    private java.time.Instant updatedAt;

    @OneToMany(mappedBy = "feature", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC")
    private java.util.List<FeatureLocation> locations = new java.util.ArrayList<>();

    protected ParkingFeature() {
    }

    public ParkingFeature(Facility facility, String featureName) {
        this.facility = facility;
        this.featureName = featureName;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public String getFeatureName() { return featureName; }
    public FeatureCategory getCategory() { return category == null ? FeatureCategory.OTHER : category; }
    public String getDescription() { return description; }
    public FeatureStatus getStatus() { return status == null ? FeatureStatus.ACTIVE : status; }
    public String getAttributesJson() { return attributesJson; }
    public java.time.Instant getUpdatedAt() { return updatedAt; }
    public java.util.List<FeatureLocation> getLocations() { return locations; }

    public void configure(String featureName, FeatureCategory category, String description, FeatureStatus status, String attributesJson) {
        this.featureName = featureName;
        this.category = category;
        this.description = description;
        this.status = status;
        this.attributesJson = attributesJson;
    }
}
