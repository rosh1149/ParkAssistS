package com.parkassist.parking.entity;

import com.parkassist.auth.entity.User;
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
@Table(name = "parking_slot_status_history")
public class ParkingSlotStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "slot_id", nullable = false, updatable = false)
    private ParkingSlot slot;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 20)
    private ParkingSlotStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 20)
    private ParkingSlotStatus newStatus;

    @Column(length = 255)
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by_user_id")
    private User changedBy;

    @CreationTimestamp
    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    protected ParkingSlotStatusHistory() {
    }

    public ParkingSlotStatusHistory(
            ParkingSlot slot,
            ParkingSlotStatus previousStatus,
            ParkingSlotStatus newStatus,
            String reason,
            User changedBy
    ) {
        this.slot = slot;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.reason = reason;
        this.changedBy = changedBy;
    }

    public UUID getId() { return id; }
    public ParkingSlot getSlot() { return slot; }
    public ParkingSlotStatus getPreviousStatus() { return previousStatus; }
    public ParkingSlotStatus getNewStatus() { return newStatus; }
    public String getReason() { return reason; }
    public User getChangedBy() { return changedBy; }
    public Instant getChangedAt() { return changedAt; }
}
