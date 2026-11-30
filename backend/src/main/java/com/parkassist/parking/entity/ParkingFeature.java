package com.parkassist.parking.entity;

import com.parkassist.facility.entity.Facility;
import jakarta.persistence.Column;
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

    protected ParkingFeature() {
    }

    public ParkingFeature(Facility facility, String featureName) {
        this.facility = facility;
        this.featureName = featureName;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public String getFeatureName() { return featureName; }
}
