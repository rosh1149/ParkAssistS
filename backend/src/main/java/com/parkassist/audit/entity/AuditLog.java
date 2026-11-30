package com.parkassist.audit.entity;

import com.parkassist.auth.entity.User;
import com.parkassist.facility.entity.Facility;
import com.parkassist.parking.entity.ParkingSlot;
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
@Table(name = "audit_logs")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false, updatable = false)
    private Facility facility;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_id", updatable = false)
    private User actorUser;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 32)
    private AuditActionType actionType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "original_slot_id")
    private ParkingSlot originalSlot;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manual_slot_id")
    private ParkingSlot selectedSlot;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(columnDefinition = "TEXT")
    private String notes;

    protected AuditLog() {
    }

    public AuditLog(Facility facility, User actorUser, AuditActionType actionType, ParkingSlot originalSlot, ParkingSlot selectedSlot, String notes) {
        this.facility = facility;
        this.actorUser = actorUser;
        this.actionType = actionType;
        this.originalSlot = originalSlot;
        this.selectedSlot = selectedSlot;
        this.notes = notes;
    }

    public static AuditLog adminBootstrap(Facility facility) {
        AuditLog log = new AuditLog();
        log.facility = facility;
        log.actionType = AuditActionType.ADMIN_BOOTSTRAPPED;
        log.notes = "Administrator account created through controlled one-time bootstrap.";
        return log;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public User getActorUser() { return actorUser; }
    public AuditActionType getActionType() { return actionType; }
    public ParkingSlot getOriginalSlot() { return originalSlot; }
    public ParkingSlot getSelectedSlot() { return selectedSlot; }
    public Instant getCreatedAt() { return createdAt; }
    public String getNotes() { return notes; }
}
