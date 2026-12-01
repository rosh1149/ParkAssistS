package com.parkassist.parking.service;

import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.audit.service.AuditService;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.InvalidTicketException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.common.util.LicensePlates;
import com.parkassist.parking.dto.ExitResponse;
import com.parkassist.parking.entity.ParkingAreaType;
import com.parkassist.parking.entity.ParkingSession;
import com.parkassist.parking.entity.ParkingSessionStatus;
import com.parkassist.parking.entity.ParkingSlotStatus;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingSessionRepository;
import com.parkassist.parking.repository.ParkingSlotRepository;
import com.parkassist.payment.dto.PaymentResponse;
import com.parkassist.payment.entity.Payment;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.entity.PaymentStatus;
import com.parkassist.payment.repository.PaymentRepository;
import com.parkassist.payment.service.PaymentService;
import com.parkassist.payment.service.SessionChargeService;
import com.parkassist.realtime.service.LiveAvailabilityPublisher;
import com.parkassist.ticket.dto.ActiveSessionResponse;
import com.parkassist.ticket.entity.Ticket;
import com.parkassist.ticket.repository.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class ExitService {
    private static final DateTimeFormatter CLOSED_AT = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm 'UTC'")
            .withZone(ZoneId.of("UTC"));

    private final ParkingSessionRepository sessionRepository;
    private final TicketRepository ticketRepository;
    private final PaymentRepository paymentRepository;
    private final ParkingAreaRepository areaRepository;
    private final ParkingSlotRepository slotRepository;
    private final UserRepository userRepository;
    private final SessionChargeService chargeService;
    private final PaymentService paymentService;
    private final AuditService auditService;
    private final LiveAvailabilityPublisher livePublisher;

    public ExitService(ParkingSessionRepository sessionRepository, TicketRepository ticketRepository,
                       PaymentRepository paymentRepository, ParkingAreaRepository areaRepository,
                       ParkingSlotRepository slotRepository, UserRepository userRepository,
                       SessionChargeService chargeService, PaymentService paymentService, AuditService auditService,
                       LiveAvailabilityPublisher livePublisher) {
        this.sessionRepository = sessionRepository;
        this.ticketRepository = ticketRepository;
        this.paymentRepository = paymentRepository;
        this.areaRepository = areaRepository;
        this.slotRepository = slotRepository;
        this.userRepository = userRepository;
        this.chargeService = chargeService;
        this.paymentService = paymentService;
        this.auditService = auditService;
        this.livePublisher = livePublisher;
    }

    @Transactional(readOnly = true)
    public ActiveSessionResponse findByTicket(UUID facilityId, String ticketNumber) {
        String number = ticketNumber == null ? "" : ticketNumber.trim().toUpperCase(Locale.ROOT);
        Ticket ticket = ticketRepository.findByTicketNumber(number)
                .orElseThrow(() -> new InvalidTicketException("Ticket " + number + " was not found. Check the number or search by vehicle registration."));
        ParkingSession session = sessionRepository.findFirstByFacilityIdAndTicketTicketNumberAndStatus(
                        facilityId, ticket.getTicketNumber(), ParkingSessionStatus.ACTIVE)
                .orElseGet(() -> {
                    throw closedOrMissing(facilityId, ticket.getTicketNumber());
                });
        return view(session, Instant.now());
    }

    @Transactional(readOnly = true)
    public ActiveSessionResponse findByLicensePlate(UUID facilityId, String licensePlate) {
        String key = LicensePlates.matchKey(licensePlate);
        if (key.isEmpty()) throw new BusinessRuleException("Enter a vehicle registration number to search.");
        List<ParkingSession> sessions = sessionRepository.findByPlateKeyAndStatus(facilityId, key, ParkingSessionStatus.ACTIVE);
        if (sessions.isEmpty()) {
            throw new ResourceNotFoundException("No vehicle with registration " + licensePlate.trim().toUpperCase(Locale.ROOT) + " is currently parked here.");
        }
        return view(sessions.get(0), Instant.now());
    }

    /** Ticket number first, then registration number, so staff can type or scan either. */
    @Transactional(readOnly = true)
    public ActiveSessionResponse lookup(UUID facilityId, String query) {
        String value = query == null ? "" : query.trim();
        if (value.isEmpty()) throw new BusinessRuleException("Enter a ticket number or vehicle registration number.");
        if (ticketRepository.findByTicketNumber(value.toUpperCase(Locale.ROOT)).isPresent()) {
            return findByTicket(facilityId, value);
        }
        return findByLicensePlate(facilityId, value);
    }

    @Transactional
    public ExitResponse complete(UUID facilityId, UUID userId, UUID sessionId, UUID paymentId, PaymentMethod paymentMethod) {
        Locked locked = lock(facilityId, sessionId);
        User actor = userRepository.findByIdAndFacilityId(userId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Exit user not found"));
        Instant now = Instant.now();
        SessionChargeService.ChargeQuote quote = chargeService.quote(locked.session, now);

        if (paymentMethod != null) {
            if (paymentMethod.requiresVerification()) {
                throw new BusinessRuleException("VERIFICATION_REQUIRED",
                        "Bank transfers must be recorded and verified before the exit can be completed.");
            }
            if (quote.balanceDue().signum() <= 0) {
                throw new ConflictException("No payment is due for this session; complete the exit without a payment method.");
            }
            paymentService.collect(locked.session, actor, paymentMethod, null, now);
            quote = chargeService.quote(locked.session, now);
        } else if (quote.refundDue().signum() > 0) {
            // Legacy pay-at-entry sessions prepaid for an estimated stay longer than the actual stay.
            Payment refund = paymentRepository.saveAndFlush(new Payment(locked.session, quote.refundDue(),
                    PaymentStatus.REFUNDED, PaymentMethod.OTHER, actor, null));
            auditService.record(locked.session.getFacility(), actor, AuditActionType.PAYMENT_RECORDED, null, locked.slotOrNull(),
                    "Early exit refund " + refund.getId() + " of ₹" + quote.refundDue().toPlainString());
            quote = chargeService.quote(locked.session, now);
        }

        if (quote.pendingAmount().signum() > 0 && !quote.settled()) {
            throw new ConflictException("Bank transfer of ₹" + quote.pendingAmount().toPlainString()
                    + " is awaiting verification. Verify it before releasing the vehicle.");
        }
        if (!quote.settled()) {
            throw new ConflictException("Unpaid balance of ₹" + quote.outstanding().toPlainString()
                    + ". Collect payment or ask an administrator to authorise the exit.");
        }
        return close(locked, actor, quote, now, null, null);
    }

    @Transactional
    public ExitResponse overrideExit(UUID facilityId, UUID adminId, UUID sessionId, String reason) {
        Locked locked = lock(facilityId, sessionId);
        User admin = userRepository.findByIdAndFacilityId(adminId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Administrator not found"));
        Instant now = Instant.now();
        SessionChargeService.ChargeQuote quote = chargeService.quote(locked.session, now);
        BigDecimal waived = quote.outstanding();
        return close(locked, admin, quote, now, waived, reason.trim());
    }

    private ExitResponse close(Locked locked, User actor, SessionChargeService.ChargeQuote quote, Instant now,
                               BigDecimal waived, String overrideReason) {
        ParkingSession session = locked.session;
        session.complete(actor, now);
        session.setFinalCharge(quote.charge());
        if (overrideReason != null) session.recordOverride(waived, overrideReason);

        if (locked.slot != null) {
            if (locked.slot.getStatus() != ParkingSlotStatus.OCCUPIED) {
                throw new ConflictException("Parking slot state does not match the active session");
            }
            locked.slot.setStatus(ParkingSlotStatus.AVAILABLE);
            locked.slot.setHeldUntil(null);
        } else if (locked.area.getAreaType() == ParkingAreaType.CAPACITY_BASED) {
            locked.area.releaseCapacity();
        }

        String ticket = session.getTicket().getTicketNumber();
        if (overrideReason != null) {
            auditService.record(session.getFacility(), actor, AuditActionType.EXIT_OVERRIDE, null, locked.slot,
                    "Exit authorised for ticket " + ticket + " with ₹" + waived.toPlainString() + " unpaid. Reason: " + overrideReason);
        }
        auditService.record(session.getFacility(), actor, AuditActionType.EXIT_COMPLETED, null, locked.slot,
                "Ticket " + ticket + " exited after " + quote.billedMinutes() + " min; charge ₹" + quote.charge().toPlainString()
                        + ", paid ₹" + quote.netPaid().toPlainString());
        livePublisher.publishVehicleExit(session.getFacility().getId(), session.getId(),
                session.getVehicle().getLicensePlate(), locked.area.getId(), locked.slot != null ? locked.slot.getId() : null);
        livePublisher.publishAvailabilitySnapshot(session.getFacility().getId());
        return new ExitResponse(session.getId(), session.getStatus(), now, quote.netPaid(), quote.refundedAmount(),
                quote.charge(), ticket, session.getVehicle().getLicensePlate(), session.getEntryTime(),
                quote.billedMinutes(), waived == null ? BigDecimal.ZERO : waived, overrideReason != null);
    }

    private Locked lock(UUID facilityId, UUID sessionId) {
        ParkingSession snapshot = sessionRepository.findByIdAndFacilityId(sessionId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking session not found"));
        var area = areaRepository.findByIdAndFacilityIdForUpdate(snapshot.getArea().getId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking area not found"));
        var slot = snapshot.getSlot() == null ? null : slotRepository.findByIdAndFacilityIdForUpdate(snapshot.getSlot().getId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking slot not found"));
        ParkingSession session = sessionRepository.findByIdAndFacilityIdForUpdate(sessionId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking session not found"));
        if (session.getStatus() != ParkingSessionStatus.ACTIVE) {
            throw new com.parkassist.common.exception.InvalidStateException("This vehicle has already exited"
                    + (session.getExitTime() != null ? " at " + CLOSED_AT.format(session.getExitTime()) : "") + ".");
        }
        return new Locked(session, area, slot);
    }

    private RuntimeException closedOrMissing(UUID facilityId, String ticketNumber) {
        return sessionRepository.findFirstByFacilityIdAndTicketTicketNumber(facilityId, ticketNumber)
                .<RuntimeException>map(session -> new InvalidTicketException("Ticket " + ticketNumber + " is already closed"
                        + (session.getExitTime() != null ? " (exited " + CLOSED_AT.format(session.getExitTime()) + ")" : "") + "."))
                .orElseGet(() -> new InvalidTicketException("Ticket " + ticketNumber + " does not belong to this facility."));
    }

    private ActiveSessionResponse view(ParkingSession session, Instant now) {
        List<Payment> payments = paymentRepository.findAllBySessionIdOrderByPaymentTimeAsc(session.getId());
        SessionChargeService.ChargeQuote quote = chargeService.quote(session, payments, now);
        Payment latest = payments.stream().filter(payment -> payment.getPaymentStatus() == PaymentStatus.COMPLETED)
                .max(Comparator.comparing(Payment::getPaymentTime)).orElse(null);
        String blocked = null;
        if (quote.pendingAmount().signum() > 0 && !quote.settled()) {
            blocked = "Bank transfer of ₹" + quote.pendingAmount().toPlainString() + " awaiting verification";
        } else if (!quote.settled()) {
            blocked = "₹" + quote.outstanding().toPlainString() + " to collect";
        }
        return new ActiveSessionResponse(
                session.getId(),
                session.getTicket().getTicketNumber(),
                session.getVehicle().getLicensePlate(),
                session.getEntryTime(),
                quote.charge(),
                quote.paymentTiming(),
                latest == null ? null : latest.getId(),
                latest == null ? null : latest.getPaymentStatus(),
                latest == null ? null : latest.getPaymentMethod(),
                quote.netPaid(),
                quote.balanceDue(),
                quote.refundDue(),
                session.getEstimatedDurationMinutes(),
                Math.max(1, Duration.between(session.getEntryTime(), now).toMinutes()),
                session.getStatus(),
                session.getVehicle().getCategory(),
                session.getVehicle().isElectric(),
                session.getArea().getName(),
                session.getSlot() == null ? null : session.getSlot().getSlotNumber(),
                now,
                quote.pendingAmount(),
                quote.outstanding(),
                blocked == null,
                blocked,
                SessionChargeService.describe(quote.rule()),
                payments.stream().map(PaymentResponse::from).toList()
        );
    }

    private record Locked(ParkingSession session, com.parkassist.parking.entity.ParkingArea area,
                          com.parkassist.parking.entity.ParkingSlot slot) {
        com.parkassist.parking.entity.ParkingSlot slotOrNull() {
            return slot;
        }
    }
}
