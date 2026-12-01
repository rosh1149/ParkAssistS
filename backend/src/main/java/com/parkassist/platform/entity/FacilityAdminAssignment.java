package com.parkassist.platform.entity;

import com.parkassist.auth.entity.User;
import com.parkassist.facility.entity.Facility;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/** Grants a facility administrator access to a facility. Only Super Admins create or remove assignments. */
@Entity
@Table(name = "facility_admin_assignments",
        uniqueConstraints = @UniqueConstraint(name = "uk_admin_assignment_user_facility", columnNames = {"user_id", "facility_id"}),
        indexes = @Index(name = "idx_admin_assignment_facility", columnList = "facility_id"))
public class FacilityAdminAssignment {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false, updatable = false)
    private Facility facility;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_by_user_id", updatable = false)
    private User assignedBy;

    @CreationTimestamp
    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;

    protected FacilityAdminAssignment() {
    }

    public FacilityAdminAssignment(User user, Facility facility, User assignedBy) {
        this.user = user;
        this.facility = facility;
        this.assignedBy = assignedBy;
    }

    public UUID getId() { return id; }
    public User getUser() { return user; }
    public Facility getFacility() { return facility; }
    public User getAssignedBy() { return assignedBy; }
    public Instant getAssignedAt() { return assignedAt; }
}
