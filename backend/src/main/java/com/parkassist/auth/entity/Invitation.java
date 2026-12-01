package com.parkassist.auth.entity;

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
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "invitations")
public class Invitation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 64)
    private String code;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "facility_id")
    private Facility facility;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role = UserRole.ADMIN;

    @Column(name = "created_by")
    private String createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "used_by")
    private String usedBy;

    /** Maximum registrations this code may start. Legacy single-use codes are backfilled to 1. */
    @Column(name = "max_uses")
    private Integer maxUses = 1;

    @Column(name = "use_count")
    private Integer useCount = 0;

    /** False once revoked. Null on legacy rows (treated as active). */
    @Column(name = "is_active")
    private Boolean active = true;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoked_by", length = 100)
    private String revokedBy;

    /** When true, registrations with this code wait for Super Admin approval before anything is created. */
    @Column(name = "requires_approval")
    private Boolean requiresApproval = true;

    /** Organisation or facility the code was issued for (informational, shown on review). */
    @Column(name = "intended_for", length = 150)
    private String intendedFor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id")
    private User createdByUser;

    protected Invitation() {
    }

    public Invitation(String code, Facility facility, UserRole role, String createdBy, Instant expiresAt) {
        this.code = code;
        this.facility = facility;
        this.role = role != null ? role : UserRole.ADMIN;
        this.createdBy = createdBy;
        this.expiresAt = expiresAt;
    }

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public Facility getFacility() { return facility; }
    public UserRole getRole() { return role; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getUsedAt() { return usedAt; }
    public String getUsedBy() { return usedBy; }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    public boolean isUsed() {
        return getUseCount() >= getMaxUses();
    }

    public boolean isActive() {
        return active == null || active;
    }

    public int getMaxUses() { return maxUses == null ? 1 : maxUses; }
    public int getUseCount() { return useCount == null ? (usedAt != null ? 1 : 0) : useCount; }
    public Instant getRevokedAt() { return revokedAt; }
    public String getRevokedBy() { return revokedBy; }
    public boolean isRequiresApproval() { return requiresApproval == null || requiresApproval; }
    public String getIntendedFor() { return intendedFor; }
    public User getCreatedByUser() { return createdByUser; }

    public void configure(int maxUses, boolean requiresApproval, String intendedFor, User createdByUser) {
        this.maxUses = maxUses;
        this.requiresApproval = requiresApproval;
        this.intendedFor = intendedFor;
        this.createdByUser = createdByUser;
    }

    /** Usable when active, not expired and below its usage limit. */
    public boolean isUsable() {
        return isActive() && !isExpired() && !isUsed();
    }

    public void markUsed(String username) {
        this.useCount = getUseCount() + 1;
        this.usedAt = Instant.now();
        this.usedBy = username;
    }

    public void revoke(String username) {
        this.active = false;
        this.revokedAt = Instant.now();
        this.revokedBy = username;
    }
}
