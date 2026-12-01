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

    /** Human-friendly unique identifier, e.g. FAC-00012. Null only for rows created before it existed (backfilled). */
    @Column(name = "facility_code", length = 16)
    private String code;

    /** Null on legacy rows until the migration backfills them; treated as ACTIVE. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16)
    private FacilityStatus status = FacilityStatus.ACTIVE;

    @Column(name = "status_reason", length = 500)
    private String statusReason;

    @Column(name = "status_changed_at")
    private Instant statusChangedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "registration_source", length = 20)
    private RegistrationSource registrationSource;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "state", length = 100)
    private String state;

    @Column(name = "postal_code", length = 12)
    private String postalCode;

    @Column(name = "contact_phone", length = 20)
    private String contactPhone;

    @Column(name = "contact_email", length = 150)
    private String contactEmail;

    /** Declared capacity at registration; actual capacity comes from configured areas and slots. */
    @Column(name = "declared_capacity")
    private Integer declaredCapacity;

    @Column(name = "floor_count")
    private Integer floorCount;

    @Column(name = "operating_hours", length = 100)
    private String operatingHours;

    @Column(name = "description", length = 1000)
    private String description;

    @org.hibernate.annotations.UpdateTimestamp
    // The default lets the column be added to tables that already hold facilities.
    @org.hibernate.annotations.ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "updated_at")
    private Instant updatedAt;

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

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public FacilityStatus getStatus() { return status == null ? FacilityStatus.ACTIVE : status; }
    public String getStatusReason() { return statusReason; }
    public Instant getStatusChangedAt() { return statusChangedAt; }
    public RegistrationSource getRegistrationSource() { return registrationSource == null ? RegistrationSource.LEGACY : registrationSource; }
    public void setRegistrationSource(RegistrationSource registrationSource) { this.registrationSource = registrationSource; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public String getPostalCode() { return postalCode; }
    public void setPostalCode(String postalCode) { this.postalCode = postalCode; }
    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }
    public String getContactEmail() { return contactEmail; }
    public void setContactEmail(String contactEmail) { this.contactEmail = contactEmail; }
    public Integer getDeclaredCapacity() { return declaredCapacity; }
    public void setDeclaredCapacity(Integer declaredCapacity) { this.declaredCapacity = declaredCapacity; }
    public Integer getFloorCount() { return floorCount; }
    public void setFloorCount(Integer floorCount) { this.floorCount = floorCount; }
    public String getOperatingHours() { return operatingHours; }
    public void setOperatingHours(String operatingHours) { this.operatingHours = operatingHours; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Instant getUpdatedAt() { return updatedAt; }

    public boolean isOperational() {
        return getStatus() == FacilityStatus.ACTIVE;
    }

    public void changeStatus(FacilityStatus status, String reason) {
        this.status = status;
        this.statusReason = reason;
        this.statusChangedAt = Instant.now();
    }
}
