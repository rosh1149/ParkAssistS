package com.parkassist.detection.entity;

import com.parkassist.facility.entity.Facility;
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

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "physical_detection_events")
public class PhysicalDetectionEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @Column(name = "sensor_id", nullable = false, length = 64)
    private String sensorId;

    @Enumerated(EnumType.STRING)
    @Column(name = "sensor_type", nullable = false, length = 32)
    private SensorType sensorType;

    @Enumerated(EnumType.STRING)
    @Column(name = "gate_type", nullable = false, length = 16)
    private GateType gateType;

    @Column(name = "license_plate", nullable = false, length = 32)
    private String licensePlate;

    @Column(name = "confidence", nullable = false)
    private double confidence = 0.95;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private DetectionStatus status;

    @Column(name = "notes", length = 512)
    private String notes;

    @Column(name = "detected_at", nullable = false, updatable = false)
    private Instant detectedAt = Instant.now();

    protected PhysicalDetectionEvent() {}

    public PhysicalDetectionEvent(Facility facility, String sensorId, SensorType sensorType,
                                  GateType gateType, String licensePlate, double confidence,
                                  DetectionStatus status, String notes) {
        this.facility = facility;
        this.sensorId = sensorId;
        this.sensorType = sensorType;
        this.gateType = gateType;
        this.licensePlate = licensePlate;
        this.confidence = confidence;
        this.status = status;
        this.notes = notes;
        this.detectedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public String getSensorId() { return sensorId; }
    public SensorType getSensorType() { return sensorType; }
    public GateType getGateType() { return gateType; }
    public String getLicensePlate() { return licensePlate; }
    public double getConfidence() { return confidence; }
    public DetectionStatus getStatus() { return status; }
    public String getNotes() { return notes; }
    public Instant getDetectedAt() { return detectedAt; }
}
