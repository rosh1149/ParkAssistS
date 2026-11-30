package com.parkassist.allocation.entity;

import com.parkassist.auth.entity.User;
import com.parkassist.facility.entity.Facility;
import com.parkassist.parking.entity.ParkingArea;
import com.parkassist.parking.entity.ParkingSlot;
import com.parkassist.parking.entity.Vehicle;
import com.parkassist.parking.entity.ParkingRequirement;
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
@Table(name = "parking_assignments")
public class ParkingAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "facility_id", nullable = false, updatable = false)
    private Facility facility;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false, updatable = false)
    private Vehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "area_id", nullable = false, updatable = false)
    private ParkingArea area;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "slot_id", updatable = false)
    private ParkingSlot slot;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "entry_staff_id", nullable = false, updatable = false)
    private User entryStaff;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requirement_id", nullable = false, updatable = false)
    private ParkingRequirement requirement;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AssignmentStatus status = AssignmentStatus.HELD;

    protected ParkingAssignment() {
    }

    public ParkingAssignment(Facility facility, Vehicle vehicle, ParkingArea area, ParkingSlot slot, User entryStaff, ParkingRequirement requirement, Instant expiresAt) {
        this.facility = facility;
        this.vehicle = vehicle;
        this.area = area;
        this.slot = slot;
        this.entryStaff = entryStaff;
        this.requirement = requirement;
        this.expiresAt = expiresAt;
    }

    public UUID getId() { return id; }
    public Facility getFacility() { return facility; }
    public Vehicle getVehicle() { return vehicle; }
    public ParkingArea getArea() { return area; }
    public ParkingSlot getSlot() { return slot; }
    public User getEntryStaff() { return entryStaff; }
    public ParkingRequirement getRequirement() { return requirement; }
    public Instant getExpiresAt() { return expiresAt; }
    public AssignmentStatus getStatus() { return status; }
    public void setStatus(AssignmentStatus status) { this.status = status; }
}
