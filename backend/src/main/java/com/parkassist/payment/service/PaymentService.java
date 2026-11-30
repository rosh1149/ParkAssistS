package com.parkassist.payment.service;

import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.audit.service.AuditService;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.InvalidStateException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.parking.entity.ParkingSession;
import com.parkassist.parking.entity.ParkingSessionStatus;
import com.parkassist.parking.repository.ParkingSessionRepository;
import com.parkassist.payment.dto.PaymentResponse;
import com.parkassist.payment.dto.RecordPaymentRequest;
import com.parkassist.payment.entity.Payment;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.entity.PaymentStatus;
import com.parkassist.payment.repository.PaymentRepository;
import com.parkassist.pricing.entity.PaymentTiming;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Records customer payments against a parking session.
 *
 * <p>The amount is always the server-calculated balance due ({@link SessionChargeService}). Clients choose only
 * the method. Counter methods (cash, UPI, card) settle immediately. Bank transfers are stored as PENDING with the
 * customer's transaction reference and count as paid only after verification.
 */
@Service
public class PaymentService {
    private static final Pattern REFERENCE = Pattern.compile("^[A-Za-z0-9-]{6,30}$");

    private final PaymentRepository paymentRepository;
    private final ParkingSessionRepository sessionRepository;
    private final UserRepository userRepository;
    private final SessionChargeService chargeService;
    private final PaymentSettingsService settingsService;
    private final AuditService auditService;

    public PaymentService(PaymentRepository paymentRepository, ParkingSessionRepository sessionRepository,
                          UserRepository userRepository, SessionChargeService chargeService,
                          PaymentSettingsService settingsService, AuditService auditService) {
        this.paymentRepository = paymentRepository;
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.chargeService = chargeService;
        this.settingsService = settingsService;
        this.auditService = auditService;
    }

    @Transactional
    public PaymentResponse record(UUID facilityId, UUID userId, RecordPaymentRequest request) {
        ParkingSession session = sessionRepository.findByIdAndFacilityIdForUpdate(request.sessionId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking session not found"));
        User actor = userRepository.findByIdAndFacilityId(userId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Executing user not found"));
        return PaymentResponse.from(collect(session, actor, request.paymentMethod(), request.transactionReference(), Instant.now()));
    }

    /**
     * Collects the current balance due. The caller must hold the session row lock (FOR UPDATE).
     */
    @Transactional
    public Payment collect(ParkingSession session, User actor, PaymentMethod method, String reference, Instant now) {
        if (session.getStatus() != ParkingSessionStatus.ACTIVE) {
            throw new InvalidStateException("Payment can only be recorded for an active session");
        }
        UUID facilityId = session.getFacility().getId();
        settingsService.assertEnabled(facilityId, method);
        SessionChargeService.ChargeQuote quote = chargeService.quote(session, now);
        if (quote.pendingAmount().signum() > 0) {
            throw new ConflictException("A bank transfer of ₹" + quote.pendingAmount().toPlainString()
                    + " is awaiting verification. Verify or reject it before collecting another payment.");
        }
        if (quote.balanceDue().signum() <= 0) {
            throw new ConflictException("Nothing to collect: this session is already fully paid.");
        }
        String cleanReference = null;
        if (method.requiresVerification()) {
            cleanReference = reference == null ? null : reference.trim().toUpperCase(Locale.ROOT);
            if (cleanReference == null || !REFERENCE.matcher(cleanReference).matches()) {
                throw new BusinessRuleException("TRANSACTION_REFERENCE_REQUIRED",
                        "Enter the bank transaction reference (UTR), 6-30 letters or digits.");
            }
            if (paymentRepository.existsBySessionFacilityIdAndTransactionReferenceIgnoreCaseAndPaymentStatusNot(
                    facilityId, cleanReference, PaymentStatus.FAILED)) {
                throw new ConflictException("Transaction reference " + cleanReference + " has already been used.");
            }
        }
        BigDecimal amount = quote.balanceDue();
        PaymentStatus status = method.requiresVerification() ? PaymentStatus.PENDING : PaymentStatus.COMPLETED;
        Payment payment = paymentRepository.saveAndFlush(new Payment(session, amount, status, method, actor, cleanReference));
        if (status == PaymentStatus.COMPLETED && quote.paymentTiming() == PaymentTiming.PAY_AT_ENTRY
                && session.getUpfrontPaidAmount() == null) {
            session.setUpfrontPaidAmount(amount);
        }
        String ticket = session.getTicket().getTicketNumber();
        if (status == PaymentStatus.PENDING) {
            auditService.record(session.getFacility(), actor, AuditActionType.PAYMENT_PENDING, null, session.getSlot(),
                    "Bank transfer of ₹" + amount.toPlainString() + " (ref " + cleanReference + ") awaiting verification for ticket " + ticket);
        } else {
            auditService.record(session.getFacility(), actor, AuditActionType.PAYMENT_RECORDED, null, session.getSlot(),
                    "Payment " + payment.getId() + " of ₹" + amount.toPlainString() + " via " + method + " for ticket " + ticket);
        }
        return payment;
    }

    @Transactional
    public PaymentResponse verify(UUID facilityId, UUID userId, UUID paymentId, boolean approved, String note) {
        Payment payment = paymentRepository.findByIdAndFacilityIdForUpdate(paymentId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
        User actor = userRepository.findByIdAndFacilityId(userId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Executing user not found"));
        if (payment.getPaymentStatus() != PaymentStatus.PENDING) {
            throw new ConflictException("This payment has already been " + payment.getPaymentStatus().name().toLowerCase(Locale.ROOT) + ".");
        }
        String cleanNote = note == null || note.isBlank() ? null : note.trim();
        if (!approved && cleanNote == null) {
            throw new BusinessRuleException("REJECTION_REASON_REQUIRED", "Give a reason when rejecting a payment.");
        }
        Instant now = Instant.now();
        ParkingSession session = payment.getSession();
        if (approved) {
            payment.verify(actor, now, cleanNote);
            auditService.record(session.getFacility(), actor, AuditActionType.PAYMENT_VERIFIED, null, session.getSlot(),
                    "Bank transfer ₹" + payment.getAmount().toPlainString() + " (ref " + payment.getTransactionReference()
                            + ") verified for ticket " + session.getTicket().getTicketNumber());
        } else {
            payment.reject(actor, now, cleanNote);
            auditService.record(session.getFacility(), actor, AuditActionType.PAYMENT_REJECTED, null, session.getSlot(),
                    "Bank transfer ₹" + payment.getAmount().toPlainString() + " (ref " + payment.getTransactionReference()
                            + ") rejected for ticket " + session.getTicket().getTicketNumber() + ": " + cleanNote);
        }
        return PaymentResponse.from(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> pending(UUID facilityId) {
        return paymentRepository.findAllByFacilityIdAndStatus(facilityId, PaymentStatus.PENDING).stream()
                .map(PaymentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(UUID facilityId, UUID sessionId, UUID paymentId) {
        Payment payment = paymentRepository.findByIdAndSessionIdAndSessionFacilityId(paymentId, sessionId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
        return PaymentResponse.from(payment);
    }
}
