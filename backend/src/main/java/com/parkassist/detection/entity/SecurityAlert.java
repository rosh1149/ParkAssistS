package com.parkassist.detection.entity;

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

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "security_alerts")
public class SecurityAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @Column(name = "alert_type", nullable = false, length = 64)
    private String alertType; // UNAUTHORIZED_EXIT, ANOMALY, UNREGISTERED_VEHICLE

    @Column(name = "license_plate", nullable = false, length = 32)
    private String licensePlate;

    @Column(name = "sensor_id", nullable = false, length = 64)
    private String sensorId;

    @Column(name = "message", nullable = false, length = 512)
    private String message;

    @Column(name = "severity", nullable = false, length = 16)
    private String severity = "HIGH"; // HIGH, MEDIUM, LOW

    @Column(name = "resolved", nullable = false)
    private boolean resolved = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolved_by", length = 64)
    private String resolvedBy;

    protected SecurityAlert() {}

    public SecurityAlert(Facility facility, String alertType, String licensePlate,
                         String sensorId, String message, String severity) {
        this.facility = facility;
        this.alertType = alertType;
        this.licensePlate = licensePlate;
        this.sensorId = sensorId;
        this.message = message;
        this.severity = severity != null ? severity : "HIGH";
        this.resolved = false;
        this.createdAt = Instant.now();
    }

    public void resolve(String username) {
        this.resolved = true;
        this.resolvedAt = Instant.now();
        this.resolvedBy = username;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public String getAlertType() { return alertType; }
    public String getLicensePlate() { return licensePlate; }
    public String getSensorId() { return sensorId; }
    public String getMessage() { return message; }
    public String getSeverity() { return severity; }
    public boolean isResolved() { return resolved; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public String getResolvedBy() { return resolvedBy; }
}
