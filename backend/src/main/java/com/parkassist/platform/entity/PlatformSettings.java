package com.parkassist.platform.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/** Singleton row (id = 1) holding platform-wide settings and the Super Admin bootstrap lock. */
@Entity
@Table(name = "platform_settings")
public class PlatformSettings {
    public static final int SINGLETON_ID = 1;

    @Id
    private Integer id;

    /** When false, invitation codes cannot be used to submit registrations (Super Admin can still register). */
    @Column(name = "invitation_registration_enabled", nullable = false)
    private boolean invitationRegistrationEnabled = true;

    @Column(name = "default_invitation_expiry_hours", nullable = false)
    private int defaultInvitationExpiryHours = 72;

    @Column(name = "max_invitation_uses", nullable = false)
    private int maxInvitationUses = 25;

    @Column(name = "support_email", length = 150)
    private String supportEmail;

    /** Set once the initial Super Admin has been provisioned; bootstrap never runs again afterwards. */
    @Column(name = "super_admin_bootstrapped_at")
    private Instant superAdminBootstrappedAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "updated_by_user_id")
    private UUID updatedByUserId;

    protected PlatformSettings() {
    }

    public PlatformSettings(Integer id) {
        this.id = id;
    }

    public Integer getId() { return id; }
    public boolean isInvitationRegistrationEnabled() { return invitationRegistrationEnabled; }
    public int getDefaultInvitationExpiryHours() { return defaultInvitationExpiryHours; }
    public int getMaxInvitationUses() { return maxInvitationUses; }
    public String getSupportEmail() { return supportEmail; }
    public Instant getSuperAdminBootstrappedAt() { return superAdminBootstrappedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public UUID getUpdatedByUserId() { return updatedByUserId; }

    public void update(boolean invitationRegistrationEnabled, int defaultInvitationExpiryHours, int maxInvitationUses,
                       String supportEmail, UUID updatedBy) {
        this.invitationRegistrationEnabled = invitationRegistrationEnabled;
        this.defaultInvitationExpiryHours = defaultInvitationExpiryHours;
        this.maxInvitationUses = maxInvitationUses;
        this.supportEmail = supportEmail;
        this.updatedByUserId = updatedBy;
    }

    public void markSuperAdminBootstrapped() {
        if (superAdminBootstrappedAt == null) superAdminBootstrappedAt = Instant.now();
    }
}
