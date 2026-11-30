package com.parkassist.parking.service;

import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.audit.service.AuditService;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.InvalidStateException;
import com.parkassist.common.exception.InvalidTicketException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.parking.dto.ExitResponse;
import com.parkassist.parking.entity.ParkingAreaType;
import com.parkassist.parking.entity.ParkingSession;
import com.parkassist.parking.entity.ParkingSessionStatus;
import com.parkassist.parking.entity.ParkingSlotStatus;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingSessionRepository;
import com.parkassist.parking.repository.ParkingSlotRepository;
import com.parkassist.payment.entity.PaymentStatus;
import com.parkassist.payment.entity.Payment;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.repository.PaymentRepository;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.pricing.service.PricingService;
import com.parkassist.ticket.dto.ActiveSessionResponse;
import com.parkassist.ticket.entity.Ticket;
import com.parkassist.ticket.repository.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class ExitService {

    private final ParkingSessionRepository sessionRepository;
    private final TicketRepository ticketRepository;
    private final PaymentRepository paymentRepository;
    private final ParkingAreaRepository areaRepository;
    private final ParkingSlotRepository slotRepository;
    private final UserRepository userRepository;
    private final PricingService pricingService;
    private final AuditService auditService;
    private final com.parkassist.realtime.service.LiveAvailabilityPublisher livePublisher;

    public ExitService(ParkingSessionRepository sessionRepository, TicketRepository ticketRepository,
                       PaymentRepository paymentRepository, ParkingAreaRepository areaRepository,
                       ParkingSlotRepository slotRepository, UserRepository userRepository,
                       PricingService pricingService, AuditService auditService,
                       com.parkassist.realtime.service.LiveAvailabilityPublisher livePublisher) {
        this.sessionRepository = sessionRepository;
        this.ticketRepository = ticketRepository;
        this.paymentRepository = paymentRepository;
        this.areaRepository = areaRepository;
        this.slotRepository = slotRepository;
        this.userRepository = userRepository;
        this.pricingService = pricingService;
        this.auditService = auditService;
        this.livePublisher = livePublisher;
    }

    @Transactional(readOnly = true)
    public ActiveSessionResponse findByTicket(UUID facilityId, String ticketNumber) {
        Ticket ticket = ticketRepository.findByTicketNumber(ticketNumber)
                .orElseThrow(() -> new InvalidTicketException("Ticket was not found"));
        ParkingSession session = sessionRepository.findFirstByFacilityIdAndTicketTicketNumberAndStatus(
                        facilityId, ticket.getTicketNumber(), ParkingSessionStatus.ACTIVE)
                .orElseThrow(() -> new InvalidTicketException("No active session exists for this ticket"));
        return quote(session);
    }

    @Transactional(readOnly = true)
    public ActiveSessionResponse findByLicensePlate(UUID facilityId, String licensePlate) {
        ParkingSession session = sessionRepository.findFirstByFacilityIdAndVehicleLicensePlateIgnoreCaseAndStatus(
                        facilityId, licensePlate, ParkingSessionStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("No active session exists for this vehicle"));
        return quote(session);
    }

    @Transactional
        public ExitResponse complete(UUID facilityId, UUID userId, UUID sessionId, UUID paymentId, PaymentMethod paymentMethod) {
        ParkingSession snapshot = sessionRepository.findByIdAndFacilityId(sessionId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking session not found"));
        var area = areaRepository.findByIdAndFacilityIdForUpdate(snapshot.getArea().getId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking area not found"));
        var slot = snapshot.getSlot() == null ? null : slotRepository.findByIdAndFacilityIdForUpdate(snapshot.getSlot().getId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking slot not found"));
        ParkingSession session = sessionRepository.findByIdAndFacilityIdForUpdate(sessionId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking session not found"));
        User actor = userRepository.findByIdAndFacilityId(userId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Exit user not found"));
        if (session.getStatus() != ParkingSessionStatus.ACTIVE) throw new InvalidStateException("Parking session is already completed");

        var rule = pricingService.effectiveRule(facilityId, area.getId(), session.getVehicle().getCategory(), session.getVehicle().isElectric());
        Instant exitTime = Instant.now();
        Duration actualDuration = Duration.between(session.getEntryTime(), exitTime);
        BigDecimal actualCharge = pricingService.calculate(facilityId, area.getId(), session.getVehicle().getCategory(),
                session.getVehicle().isElectric(), actualDuration);

        BigDecimal totalPaid = BigDecimal.ZERO;
        BigDecimal refundAmount = BigDecimal.ZERO;

        if (rule.getPaymentTiming() == PaymentTiming.PAY_AT_EXIT) {
            if (paymentMethod == null || paymentId != null) throw new ConflictException("Exit payment method is required; a pre-recorded payment is not accepted");
            Payment payment = paymentRepository.saveAndFlush(new Payment(session, actualCharge, PaymentStatus.COMPLETED, paymentMethod));
            totalPaid = actualCharge;
            auditService.record(session.getFacility(), actor, AuditActionType.PAYMENT_RECORDED, null, slot,
                    "Exit payment " + payment.getId() + " recorded for " + actualCharge);
        } else {
            // PAY_AT_ENTRY session
            BigDecimal upfrontPaid = session.getUpfrontPaidAmount();
            if (upfrontPaid == null) {
                upfrontPaid = paymentRepository.findAllBySessionIdAndSessionFacilityId(sessionId, facilityId).stream()
                        .filter(p -> p.getPaymentStatus() == PaymentStatus.COMPLETED)
                        .map(Payment::getAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
            }

            BigDecimal diff = actualCharge.subtract(upfrontPaid);
            if (diff.compareTo(BigDecimal.ZERO) > 0) {
                // Actual charge is higher: collect the difference
                if (paymentMethod == null) {
                    throw new ConflictException("Actual parking charge of ₹" + actualCharge + " exceeds prepaid amount of ₹" + upfrontPaid + ". Additional payment of ₹" + diff + " is required.");
                }
                Payment extraPayment = paymentRepository.saveAndFlush(new Payment(session, diff, PaymentStatus.COMPLETED, paymentMethod));
                totalPaid = upfrontPaid.add(diff);
                auditService.record(session.getFacility(), actor, AuditActionType.PAYMENT_RECORDED, null, slot,
                        "Overtime difference payment " + extraPayment.getId() + " recorded for " + diff);
            } else {
                if (paymentMethod != null) {
                    throw new ConflictException("Exit payment method is not accepted for pay-at-entry sessions when prepaid amount covers actual charge");
                }
                if (diff.compareTo(BigDecimal.ZERO) < 0) {
                    // Actual charge is lower: record the refund or amount due back to the customer
                    refundAmount = diff.abs();
                    Payment refundPayment = paymentRepository.saveAndFlush(new Payment(session, refundAmount, PaymentStatus.REFUNDED, PaymentMethod.OTHER));
                    totalPaid = actualCharge;
                    auditService.record(session.getFacility(), actor, AuditActionType.PAYMENT_RECORDED, null, slot,
                            "Early exit refund " + refundPayment.getId() + " recorded for " + refundAmount);
                } else {
                    // Exact match: space released, payment was completed at entry
                    totalPaid = upfrontPaid;
                }
            }
        }
        session.complete(actor, exitTime);
        if (slot != null) {
            if (slot.getStatus() != ParkingSlotStatus.OCCUPIED) throw new ConflictException("Parking slot state does not match the active session");
            slot.setStatus(ParkingSlotStatus.AVAILABLE);
            slot.setHeldUntil(null);
        } else if (area.getAreaType() == ParkingAreaType.CAPACITY_BASED) {
            area.releaseCapacity();
        }
        auditService.record(session.getFacility(), actor, AuditActionType.EXIT_COMPLETED, null, slot,
                "Session " + session.getId() + " completed");

        livePublisher.publishVehicleExit(session.getFacility().getId(), session.getId(),
                session.getVehicle().getLicensePlate(), area.getId(), slot != null ? slot.getId() : null);
        livePublisher.publishAvailabilitySnapshot(session.getFacility().getId());

        return new ExitResponse(session.getId(), session.getStatus(), exitTime, totalPaid, refundAmount, actualCharge);
    }

    private ActiveSessionResponse quote(ParkingSession session) {
        var rule = pricingService.effectiveRule(session.getFacility().getId(), session.getArea().getId(),
                session.getVehicle().getCategory(), session.getVehicle().isElectric());
        var paymentOpt = paymentRepository.findFirstBySessionIdAndPaymentStatusOrderByPaymentTimeDesc(session.getId(), PaymentStatus.COMPLETED);

        Instant now = Instant.now();
        Duration actualDuration = Duration.between(session.getEntryTime(), now);
        long actualMinutes = Math.max(1, actualDuration.toMinutes());
        BigDecimal actualCharge = pricingService.calculate(session.getFacility().getId(), session.getArea().getId(),
                session.getVehicle().getCategory(), session.getVehicle().isElectric(), actualDuration);

        BigDecimal upfrontPaid = session.getUpfrontPaidAmount() != null
                ? session.getUpfrontPaidAmount()
                : paymentOpt.map(Payment::getAmount).orElse(BigDecimal.ZERO);

        BigDecimal balanceDue;
        BigDecimal refundDue;

        if (rule.getPaymentTiming() == PaymentTiming.PAY_AT_ENTRY) {
            BigDecimal diff = actualCharge.subtract(upfrontPaid);
            if (diff.compareTo(BigDecimal.ZERO) > 0) {
                balanceDue = diff;
                refundDue = BigDecimal.ZERO;
            } else if (diff.compareTo(BigDecimal.ZERO) < 0) {
                balanceDue = BigDecimal.ZERO;
                refundDue = diff.abs();
            } else {
                balanceDue = BigDecimal.ZERO;
                refundDue = BigDecimal.ZERO;
            }
        } else {
            balanceDue = actualCharge;
            refundDue = BigDecimal.ZERO;
        }

        return new ActiveSessionResponse(
                session.getId(),
                session.getTicket().getTicketNumber(),
                session.getVehicle().getLicensePlate(),
                session.getEntryTime(),
                actualCharge,
                rule.getPaymentTiming(),
                paymentOpt.map(Payment::getId).orElse(null),
                paymentOpt.map(Payment::getPaymentStatus).orElse(null),
                paymentOpt.map(Payment::getPaymentMethod).orElse(null),
                upfrontPaid,
                balanceDue,
                refundDue,
                session.getEstimatedDurationMinutes(),
                actualMinutes
        );
    }
}
