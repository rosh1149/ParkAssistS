package com.parkassist.platform.entity;

import com.parkassist.auth.entity.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

/**
 * Append-only platform audit trail. Rows are never updated or deleted by the application, and a database
 * trigger rejects UPDATE and DELETE. Actor and facility are stored as identifiers plus snapshots so history
 * survives renames.
 */
@Entity
@Immutable
@Table(name = "platform_audit_logs", indexes = {
        @Index(name = "idx_platform_audit_created", columnList = "created_at"),
        @Index(name = "idx_platform_audit_action", columnList = "action"),
        @Index(name = "idx_platform_audit_facility", columnList = "facility_id"),
        @Index(name = "idx_platform_audit_actor", columnList = "actor_user_id")
})
public class PlatformAuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "actor_user_id", updatable = false)
    private UUID actorUserId;

    @Column(name = "actor_username", length = 100, updatable = false)
    private String actorUsername;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_role", length = 20, updatable = false)
    private UserRole actorRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 48, updatable = false)
    private PlatformAuditAction action;

    @Column(name = "entity_type", length = 40, updatable = false)
    private String entityType;

    @Column(name = "entity_id", length = 64, updatable = false)
    private String entityId;

    @Column(name = "facility_id", updatable = false)
    private UUID facilityId;

    @Column(name = "facility_name", length = 150, updatable = false)
    private String facilityName;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 10, updatable = false)
    private AuditOutcome outcome;

    @Column(name = "details", length = 2000, updatable = false)
    private String details;

    @Column(name = "ip_address", length = 64, updatable = false)
    private String ipAddress;

    protected PlatformAuditLog() {
    }

    public PlatformAuditLog(UUID actorUserId, String actorUsername, UserRole actorRole, PlatformAuditAction action,
                            String entityType, String entityId, UUID facilityId, String facilityName,
                            AuditOutcome outcome, String details, String ipAddress) {
        this.actorUserId = actorUserId;
        this.actorUsername = actorUsername;
        this.actorRole = actorRole;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.facilityId = facilityId;
        this.facilityName = facilityName;
        this.outcome = outcome;
        this.details = details;
        this.ipAddress = ipAddress;
    }

    public UUID getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public UUID getActorUserId() { return actorUserId; }
    public String getActorUsername() { return actorUsername; }
    public UserRole getActorRole() { return actorRole; }
    public PlatformAuditAction getAction() { return action; }
    public String getEntityType() { return entityType; }
    public String getEntityId() { return entityId; }
    public UUID getFacilityId() { return facilityId; }
    public String getFacilityName() { return facilityName; }
    public AuditOutcome getOutcome() { return outcome; }
    public String getDetails() { return details; }
    public String getIpAddress() { return ipAddress; }
}
