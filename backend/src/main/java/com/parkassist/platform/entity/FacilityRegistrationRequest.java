package com.parkassist.platform.entity;

import com.parkassist.auth.entity.Invitation;
import com.parkassist.auth.entity.User;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.FacilityType;
import com.parkassist.facility.entity.RegistrationSource;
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
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * A facility registration and its review history. Pending requests hold the requested administrator's
 * password only as a BCrypt hash, cleared once the request is decided. Nothing is created until approval.
 */
@Entity
@Table(name = "facility_registration_requests", indexes = {
        @Index(name = "idx_registration_status", columnList = "status"),
        @Index(name = "idx_registration_username", columnList = "admin_username")
})
public class FacilityRegistrationRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RegistrationStatus status = RegistrationStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RegistrationSource source;

    @Column(name = "facility_name", nullable = false, length = 150)
    private String facilityName;

    @Enumerated(EnumType.STRING)
    @Column(name = "facility_type", nullable = false, length = 20)
    private FacilityType facilityType;

    @Column(name = "address", nullable = false, length = 255)
    private String address;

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

    @Column(name = "declared_capacity")
    private Integer declaredCapacity;

    @Column(name = "floor_count")
    private Integer floorCount;

    @Column(name = "operating_hours", length = 100)
    private String operatingHours;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "hold_timeout_seconds", nullable = false)
    private int holdTimeoutSeconds;

    @Column(name = "admin_name", nullable = false, length = 150)
    private String adminName;

    @Column(name = "admin_username", nullable = false, length = 100)
    private String adminUsername;

    /** BCrypt hash of the requested password while pending; null once decided or when an existing admin is used. */
    @Column(name = "admin_password_hash", length = 255)
    private String adminPasswordHash;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invitation_id")
    private Invitation invitation;

    @CreationTimestamp
    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_user_id")
    private User reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "review_note", length = 500)
    private String reviewNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "facility_id")
    private Facility facility;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "admin_user_id")
    private User adminUser;

    protected FacilityRegistrationRequest() {
    }

    public FacilityRegistrationRequest(RegistrationSource source, String facilityName, FacilityType facilityType, String address,
                                       int holdTimeoutSeconds, String adminName, String adminUsername, String adminPasswordHash) {
        this.source = source;
        this.facilityName = facilityName;
        this.facilityType = facilityType;
        this.address = address;
        this.holdTimeoutSeconds = holdTimeoutSeconds;
        this.adminName = adminName;
        this.adminUsername = adminUsername;
        this.adminPasswordHash = adminPasswordHash;
    }

    public void details(String city, String state, String postalCode, String contactPhone, String contactEmail,
                        Integer declaredCapacity, Integer floorCount, String operatingHours, String description) {
        this.city = city;
        this.state = state;
        this.postalCode = postalCode;
        this.contactPhone = contactPhone;
        this.contactEmail = contactEmail;
        this.declaredCapacity = declaredCapacity;
        this.floorCount = floorCount;
        this.operatingHours = operatingHours;
        this.description = description;
    }

    public void attachInvitation(Invitation invitation) { this.invitation = invitation; }

    public void approve(User reviewer, String note, Facility facility, User adminUser) {
        this.status = RegistrationStatus.APPROVED;
        this.reviewedBy = reviewer;
        this.reviewedAt = Instant.now();
        this.reviewNote = note;
        this.facility = facility;
        this.adminUser = adminUser;
        this.adminPasswordHash = null;
    }

    public void reject(User reviewer, String note) {
        this.status = RegistrationStatus.REJECTED;
        this.reviewedBy = reviewer;
        this.reviewedAt = Instant.now();
        this.reviewNote = note;
        this.adminPasswordHash = null;
    }

    public UUID getId() { return id; }
    public RegistrationStatus getStatus() { return status; }
    public RegistrationSource getSource() { return source; }
    public String getFacilityName() { return facilityName; }
    public FacilityType getFacilityType() { return facilityType; }
    public String getAddress() { return address; }
    public String getCity() { return city; }
    public String getState() { return state; }
    public String getPostalCode() { return postalCode; }
    public String getContactPhone() { return contactPhone; }
    public String getContactEmail() { return contactEmail; }
    public Integer getDeclaredCapacity() { return declaredCapacity; }
    public Integer getFloorCount() { return floorCount; }
    public String getOperatingHours() { return operatingHours; }
    public String getDescription() { return description; }
    public int getHoldTimeoutSeconds() { return holdTimeoutSeconds; }
    public String getAdminName() { return adminName; }
    public String getAdminUsername() { return adminUsername; }
    public String getAdminPasswordHash() { return adminPasswordHash; }
    public Invitation getInvitation() { return invitation; }
    public Instant getSubmittedAt() { return submittedAt; }
    public User getReviewedBy() { return reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public String getReviewNote() { return reviewNote; }
    public Facility getFacility() { return facility; }
    public User getAdminUser() { return adminUser; }
}
