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
import com.parkassist.parking.entity.ParkingSession;
import com.parkassist.parking.entity.ParkingSlotStatus;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingSessionRepository;
import com.parkassist.parking.repository.ParkingSlotRepository;
import com.parkassist.payment.dto.PaymentResponse;
import com.parkassist.payment.entity.Payment;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.entity.PaymentStatus;
import com.parkassist.payment.repository.PaymentRepository;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.pricing.service.PricingService;
import com.parkassist.ticket.dto.TicketResponse;
import com.parkassist.ticket.entity.Ticket;
import com.parkassist.ticket.service.TicketService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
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
    private final PaymentRepository paymentRepository;
    private final com.parkassist.realtime.service.LiveAvailabilityPublisher livePublisher;

    public EntryService(ParkingAssignmentRepository assignmentRepository, ParkingAreaRepository areaRepository,
                        ParkingSlotRepository slotRepository, ParkingSessionRepository sessionRepository,
                        UserRepository userRepository, TicketService ticketService, AuditService auditService,
                        PricingService pricingService, PaymentRepository paymentRepository,
                        com.parkassist.realtime.service.LiveAvailabilityPublisher livePublisher) {
        this.assignmentRepository = assignmentRepository;
        this.areaRepository = areaRepository;
        this.slotRepository = slotRepository;
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.ticketService = ticketService;
        this.auditService = auditService;
        this.pricingService = pricingService;
        this.paymentRepository = paymentRepository;
        this.livePublisher = livePublisher;
    }

    @Transactional(noRollbackFor = InvalidStateException.class)
    public EntryResponse createSession(UUID facilityId, UUID userId, UUID assignmentId) {
        return createSession(facilityId, userId, assignmentId, null, null);
    }

    @Transactional(noRollbackFor = InvalidStateException.class)
    public EntryResponse createSession(UUID facilityId, UUID userId, UUID assignmentId, PaymentMethod paymentMethod) {
        return createSession(facilityId, userId, assignmentId, paymentMethod, null);
    }

    @Transactional(noRollbackFor = InvalidStateException.class)
    public EntryResponse createSession(UUID facilityId, UUID userId, UUID assignmentId, PaymentMethod paymentMethod, Integer expectedDurationMinutes) {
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

        if (slot != null) {
            if (slot.getStatus() != ParkingSlotStatus.HELD) throw new ConflictException("Held slot state no longer matches assignment");
            slot.setStatus(ParkingSlotStatus.OCCUPIED);
            slot.setHeldUntil(null);
        }
        Ticket ticket = ticketService.issue();
        ParkingSession session = sessionRepository.saveAndFlush(new ParkingSession(
                assignment.getFacility(), ticket, assignment.getVehicle(), area, slot, actor));
        assignment.getRequirement().associateSession(session);
        assignment.setStatus(AssignmentStatus.CONSUMED);
        auditService.record(assignment.getFacility(), actor, AuditActionType.TICKET_ISSUED, null, slot,
                "Ticket " + ticket.getTicketNumber() + " issued");
        auditService.record(assignment.getFacility(), actor, AuditActionType.ENTRY_CREATED, null, slot,
                "Parking session " + session.getId() + " created");

        PaymentTiming paymentTiming = PaymentTiming.PAY_AT_EXIT;
        BigDecimal entryFee = null;
        var ruleOpt = pricingService.findEffectiveRule(assignment.getFacility().getId(), area.getId(),
                assignment.getVehicle().getCategory(), assignment.getVehicle().isElectric());
        if (ruleOpt.isPresent()) {
            paymentTiming = ruleOpt.get().getPaymentTiming();
            if (paymentTiming == PaymentTiming.PAY_AT_ENTRY) {
                int durationMins = expectedDurationMinutes != null && expectedDurationMinutes > 0 ? expectedDurationMinutes : 60;
                entryFee = pricingService.calculate(assignment.getFacility().getId(), area.getId(),
                        assignment.getVehicle().getCategory(), assignment.getVehicle().isElectric(), Duration.ofMinutes(durationMins));
                session.setEstimatedDurationMinutes(durationMins);
            }
        }

        PaymentResponse paymentResponse = null;
        if (paymentMethod != null && paymentTiming == PaymentTiming.PAY_AT_ENTRY && entryFee != null) {
            Payment payment = paymentRepository.saveAndFlush(new Payment(session, entryFee, PaymentStatus.COMPLETED, paymentMethod));
            session.setUpfrontPaidAmount(entryFee);
            auditService.record(assignment.getFacility(), actor, AuditActionType.PAYMENT_RECORDED, null, slot,
                    "Payment " + payment.getId() + " recorded for " + entryFee);
            paymentResponse = new PaymentResponse(payment.getId(), session.getId(), payment.getAmount(),
                    payment.getPaymentStatus(), payment.getPaymentMethod(), payment.getPaymentTime());
        }

        livePublisher.publishVehicleEntry(assignment.getFacility().getId(), session.getId(),
                ticket.getTicketNumber(), assignment.getVehicle().getLicensePlate(),
                area.getId(), slot == null ? null : slot.getId());
        livePublisher.publishAvailabilitySnapshot(assignment.getFacility().getId());

        return new EntryResponse(session.getId(), session.getStatus(), session.getEntryTime(), area.getId(),
                slot == null ? null : slot.getId(), new TicketResponse(ticket.getId(), ticket.getTicketNumber(), ticket.getIssuedAt()),
                paymentTiming, entryFee, paymentResponse);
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
