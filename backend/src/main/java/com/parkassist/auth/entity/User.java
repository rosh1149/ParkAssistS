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
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "users",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_users_username",
                        columnNames = "username"
                )
        }
)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    /**
     * Home facility. Required for facility roles; always null for SUPER_ADMIN (enforced by a database check).
     * Facility administrators may additionally be assigned to other facilities via facility_admin_assignments.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "facility_id")
    private Facility facility;

    @Column(name = "username", nullable = false, length = 100)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private UserRole role;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "shift_zone", length = 100)
    private String shiftZone;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "mfa_enabled", nullable = false, columnDefinition = "boolean default false")
    private boolean mfaEnabled = false;

    @Column(name = "mfa_secret", length = 64)
    private String mfaSecret;

    protected User() {
        // Required by JPA
    }

    public User(
            Facility facility,
            String username,
            String passwordHash,
            UserRole role,
            String name,
            String shiftZone
    ) {
        this.facility = facility;
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
        this.name = name;
        this.shiftZone = shiftZone;
        this.active = true;
        this.mfaEnabled = false;
    }

    public UUID getId() {
        return id;
    }

    public Facility getFacility() {
        return facility;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserRole getRole() {
        return role;
    }

    public String getName() {
        return name;
    }

    public String getShiftZone() {
        return shiftZone;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setShiftZone(String shiftZone) {
        this.shiftZone = shiftZone;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public void setLastLoginAt(Instant lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public void setRole(UserRole role) {
        this.role = role;
    }

    /** Changes the default facility of a facility administrator (must be one of their assignments). */
    public void setHomeFacility(Facility facility) {
        if (role == UserRole.SUPER_ADMIN) throw new IllegalStateException("Platform administrators have no home facility");
        this.facility = facility;
    }

    public boolean isSuperAdmin() {
        return role == UserRole.SUPER_ADMIN;
    }

    /** Creates a platform administrator, who belongs to no facility. */
    public static User platformAdministrator(String username, String passwordHash, String name) {
        User user = new User();
        user.username = username;
        user.passwordHash = passwordHash;
        user.role = UserRole.SUPER_ADMIN;
        user.name = name;
        user.active = true;
        user.mfaEnabled = false;
        return user;
    }

    public boolean isMfaEnabled() {
        return mfaEnabled;
    }

    public void setMfaEnabled(boolean mfaEnabled) {
        this.mfaEnabled = mfaEnabled;
    }

    public String getMfaSecret() {
        return mfaSecret;
    }

    public void setMfaSecret(String mfaSecret) {
        this.mfaSecret = mfaSecret;
    }
}