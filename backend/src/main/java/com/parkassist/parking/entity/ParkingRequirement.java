package com.parkassist.parking.entity;

import com.parkassist.ticket.entity.Ticket;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "parking_requirements")
public class ParkingRequirement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false, updatable = false)
    private Vehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id")
    private ParkingSession session;

    @Enumerated(EnumType.STRING)
    @Column(name = "preference_type", nullable = false, length = 20)
    private RequirementPreference preference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requested_feature_id")
    private ParkingFeature requestedFeature;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ParkingRequirement() {
    }

    public ParkingRequirement(Vehicle vehicle, RequirementPreference preference, ParkingFeature requestedFeature) {
        this.vehicle = vehicle;
        this.preference = preference;
        this.requestedFeature = requestedFeature;
        if ((preference == RequirementPreference.FEATURE) != (requestedFeature != null)) {
            throw new IllegalArgumentException("A requested feature is required only for FEATURE preferences");
        }
    }

    public UUID getId() { return id; }
    public Vehicle getVehicle() { return vehicle; }
    public ParkingSession getSession() { return session; }
    public RequirementPreference getPreference() { return preference; }
    public ParkingFeature getRequestedFeature() { return requestedFeature; }
    public Instant getCreatedAt() { return createdAt; }

    public void associateSession(ParkingSession session) { this.session = session; }
}
