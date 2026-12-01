package com.parkassist.parking.service;

import com.parkassist.allocation.dto.AssignmentResponse;
import com.parkassist.allocation.entity.AssignmentStatus;
import com.parkassist.allocation.entity.ParkingAssignment;
import com.parkassist.allocation.repository.ParkingAssignmentRepository;
import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.audit.service.AuditService;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.InvalidStateException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.parking.dto.EntryResponse;
import com.parkassist.parking.entity.ParkingFeature;
import com.parkassist.parking.entity.ParkingSession;
import com.parkassist.parking.entity.ParkingSlotStatus;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingSessionRepository;
import com.parkassist.parking.repository.ParkingSlotRepository;
import com.parkassist.payment.dto.PaymentResponse;
import com.parkassist.payment.entity.Payment;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.service.PaymentService;
import com.parkassist.payment.service.SessionChargeService;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.pricing.entity.PricingRule;
import com.parkassist.pricing.service.PricingService;
import com.parkassist.realtime.service.LiveAvailabilityPublisher;
import com.parkassist.ticket.dto.TicketResponse;
import com.parkassist.ticket.entity.Ticket;
import com.parkassist.ticket.service.TicketService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class EntryService {
    private final ParkingAssignmentRepository assignmentRepository;
    private final ParkingAreaRepository areaRepository;
    private final ParkingSlotRepository slotRepository;
    private final ParkingSessionRepository sessionRepository;
    private final UserRepository userRepository;
    private final TicketService ticketService;
    private final AuditService auditService;
    private final PricingService pricingService;
    private final SessionChargeService chargeService;
    private final PaymentService paymentService;
    private final ActiveVehicleGuard activeVehicleGuard;
    private final ParkingFeatureService featureService;
    private final LiveAvailabilityPublisher livePublisher;

    public EntryService(ParkingAssignmentRepository assignmentRepository, ParkingAreaRepository areaRepository,
                        ParkingSlotRepository slotRepository, ParkingSessionRepository sessionRepository,
                        UserRepository userRepository, TicketService ticketService, AuditService auditService,
                        PricingService pricingService, SessionChargeService chargeService, PaymentService paymentService,
                        ActiveVehicleGuard activeVehicleGuard, ParkingFeatureService featureService,
                        LiveAvailabilityPublisher livePublisher) {
        this.assignmentRepository = assignmentRepository;
        this.areaRepository = areaRepository;
        this.slotRepository = slotRepository;
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.ticketService = ticketService;
        this.auditService = auditService;
        this.pricingService = pricingService;
        this.chargeService = chargeService;
        this.paymentService = paymentService;
        this.activeVehicleGuard = activeVehicleGuard;
        this.featureService = featureService;
        this.livePublisher = livePublisher;
    }

    @Transactional(noRollbackFor = InvalidStateException.class)
    public EntryResponse createSession(UUID facilityId, UUID userId, UUID assignmentId) {
        return createSession(facilityId, userId, assignmentId, null, null);
    }

    /**
     * Converts a live slot hold into a parking session and issues the ticket. The entry timestamp is assigned by
     * the server. For pay-at-entry rules the minimum chargeable period is collected when a method is supplied.
     */
    @Transactional(noRollbackFor = InvalidStateException.class)
    public EntryResponse createSession(UUID facilityId, UUID userId, UUID assignmentId, PaymentMethod paymentMethod,
                                       String transactionReference) {
        ParkingAssignment snapshot = assignmentRepository.findByIdAndFacilityId(assignmentId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking assignment not found"));
        var area = areaRepository.findByIdAndFacilityIdForUpdate(snapshot.getArea().getId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking area not found"));
        var slot = snapshot.getSlot() == null ? null : slotRepository.findByIdAndFacilityIdForUpdate(snapshot.getSlot().getId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking slot not found"));
        ParkingAssignment assignment = assignmentRepository.findByIdAndFacilityIdForUpdate(assignmentId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking assignment not found"));
        User actor = userRepository.findByIdAndFacilityId(userId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Entry user not found"));
        if (assignment.getStatus() != AssignmentStatus.HELD) throw new InvalidStateException("Assignment is no longer held");
        if (!assignment.getExpiresAt().isAfter(Instant.now())) {
            release(assignment);
            assignment.setStatus(AssignmentStatus.EXPIRED);
            throw new InvalidStateException("Parking assignment has expired");
        }
        var vehicle = assignment.getVehicle();
        activeVehicleGuard.assertCanEnter(facilityId, vehicle.getLicensePlate(), assignment.getId());
        PricingRule rule = pricingService.effectiveRule(facilityId, area.getId(), vehicle.getCategory(), vehicle.isElectric());

        if (slot != null) {
            if (slot.getStatus() != ParkingSlotStatus.HELD) throw new ConflictException("Held slot state no longer matches assignment");
            slot.setStatus(ParkingSlotStatus.OCCUPIED);
            slot.setHeldUntil(null);
        }
        Ticket ticket = ticketService.issue();
        ParkingSession session = sessionRepository.saveAndFlush(new ParkingSession(
                assignment.getFacility(), ticket, vehicle, area, slot, actor));
        assignment.getRequirement().associateSession(session);
        assignment.setStatus(AssignmentStatus.CONSUMED);
        auditService.record(assignment.getFacility(), actor, AuditActionType.TICKET_ISSUED, null, slot,
                "Ticket " + ticket.getTicketNumber() + " issued to " + vehicle.getLicensePlate());
        auditService.record(assignment.getFacility(), actor, AuditActionType.ENTRY_CREATED, null, slot,
                "Parking session " + session.getId() + " created in " + area.getName()
                        + (slot != null ? " slot " + slot.getSlotNumber() : ""));

        BigDecimal entryFee = null;
        PaymentResponse paymentResponse = null;
        if (rule.getPaymentTiming() == PaymentTiming.PAY_AT_ENTRY) {
            entryFee = chargeService.entryFee(facilityId, area.getId(), vehicle.getCategory(), vehicle.isElectric());
            if (paymentMethod != null) {
                Payment payment = paymentService.collect(session, actor, paymentMethod, transactionReference, Instant.now());
                paymentResponse = PaymentResponse.from(payment);
            }
        }

        livePublisher.publishVehicleEntry(assignment.getFacility().getId(), session.getId(),
                ticket.getTicketNumber(), vehicle.getLicensePlate(), area.getId(), slot == null ? null : slot.getId());
        livePublisher.publishAvailabilitySnapshot(assignment.getFacility().getId());

        ParkingFeature requested = assignment.getRequirement().getRequestedFeature();
        List<String> locations = requested == null ? List.of() : featureService.directions(requested.getId(), area.getId());
        return new EntryResponse(session.getId(), session.getStatus(), session.getEntryTime(), area.getId(),
                slot == null ? null : slot.getId(), new TicketResponse(ticket.getId(), ticket.getTicketNumber(), ticket.getIssuedAt()),
                rule.getPaymentTiming(), entryFee, paymentResponse, assignment.getFacility().getName(), area.getName(),
                slot == null ? null : slot.getSlotNumber(), vehicle.getLicensePlate(), vehicle.getCategory(), vehicle.isElectric(),
                SessionChargeService.describe(rule), requested == null ? null : requested.getFeatureName(), locations);
    }

    @Transactional
    public AssignmentResponse assignment(UUID facilityId, UUID assignmentId) {
        ParkingAssignment snapshot = assignmentRepository.findByIdAndFacilityId(assignmentId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking assignment not found"));
        areaRepository.findByIdAndFacilityIdForUpdate(snapshot.getArea().getId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking area not found"));
        if (snapshot.getSlot() != null) slotRepository.findByIdAndFacilityIdForUpdate(snapshot.getSlot().getId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking slot not found"));
        ParkingAssignment assignment = assignmentRepository.findByIdAndFacilityIdForUpdate(assignmentId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking assignment not found"));
        if (assignment.getStatus() == AssignmentStatus.HELD && !assignment.getExpiresAt().isAfter(Instant.now())) {
            release(assignment);
            assignment.setStatus(AssignmentStatus.EXPIRED);
        }
        return new AssignmentResponse(assignment.getId(), assignment.getStatus(), assignment.getExpiresAt(),
                assignment.getArea().getId(), assignment.getSlot() == null ? null : assignment.getSlot().getId());
    }

    private void release(ParkingAssignment assignment) {
        var area = areaRepository.findByIdAndFacilityIdForUpdate(assignment.getArea().getId(), assignment.getFacility().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Parking area not found"));
        if (assignment.getSlot() == null) {
            area.releaseCapacity();
        } else {
            var slot = slotRepository.findByIdAndFacilityIdForUpdate(assignment.getSlot().getId(), assignment.getFacility().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Parking slot not found"));
            if (slot.getStatus() == ParkingSlotStatus.HELD) {
                slot.setStatus(ParkingSlotStatus.AVAILABLE);
                slot.setHeldUntil(null);
            }
        }
    }
}
