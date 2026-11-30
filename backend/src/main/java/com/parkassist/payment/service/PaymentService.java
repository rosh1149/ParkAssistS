package com.parkassist.payment.service;

import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.audit.service.AuditService;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.common.exception.InvalidStateException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.payment.dto.PaymentResponse;
import com.parkassist.payment.dto.RecordPaymentRequest;
import com.parkassist.payment.entity.Payment;
import com.parkassist.payment.entity.PaymentStatus;
import com.parkassist.payment.repository.PaymentRepository;
import com.parkassist.parking.entity.ParkingSessionStatus;
import com.parkassist.parking.repository.ParkingSessionRepository;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.pricing.service.PricingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final ParkingSessionRepository sessionRepository;
    private final UserRepository userRepository;
    private final PricingService pricingService;
    private final AuditService auditService;

    public PaymentService(PaymentRepository paymentRepository, ParkingSessionRepository sessionRepository,
                          UserRepository userRepository, PricingService pricingService, AuditService auditService) {
        this.paymentRepository = paymentRepository;
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.pricingService = pricingService;
        this.auditService = auditService;
    }

    @Transactional
    public PaymentResponse record(UUID facilityId, UUID userId, RecordPaymentRequest request) {
        var session = sessionRepository.findByIdAndFacilityIdForUpdate(request.sessionId(), facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Parking session not found"));
        User actor = userRepository.findByIdAndFacilityId(userId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Executing user not found"));
        if (session.getStatus() != ParkingSessionStatus.ACTIVE) throw new InvalidStateException("Payment can only be recorded for an active session");
                var rule = pricingService.effectiveRule(facilityId, session.getArea().getId(), session.getVehicle().getCategory(), session.getVehicle().isElectric());
                if (rule.getPaymentTiming() == PaymentTiming.PAY_AT_EXIT) {
                        throw new BusinessRuleException("Payment for this session is collected during exit");
                }
        if (paymentRepository.findFirstBySessionIdAndPaymentStatusOrderByPaymentTimeDesc(session.getId(), PaymentStatus.COMPLETED).isPresent()) {
            throw new ConflictException("A completed payment already exists for this session");
        }
        Instant now = Instant.now();
        Duration duration;
        if (session.getEstimatedDurationMinutes() != null && session.getEstimatedDurationMinutes() > 0) {
            duration = Duration.ofMinutes(session.getEstimatedDurationMinutes());
        } else {
            duration = Duration.between(session.getEntryTime(), now);
        }
        var amount = pricingService.calculate(facilityId, session.getArea().getId(), session.getVehicle().getCategory(),
                session.getVehicle().isElectric(), duration);
        Payment payment = paymentRepository.saveAndFlush(new Payment(session, amount, PaymentStatus.COMPLETED, request.paymentMethod()));
        if (session.getUpfrontPaidAmount() == null) {
            session.setUpfrontPaidAmount(amount);
        }
        auditService.record(session.getFacility(), actor, AuditActionType.PAYMENT_RECORDED, null, session.getSlot(),
                "Payment " + payment.getId() + " recorded for " + amount);
        return response(payment);
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(UUID facilityId, UUID sessionId, UUID paymentId) {
        Payment payment = paymentRepository.findByIdAndSessionIdAndSessionFacilityId(paymentId, sessionId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
        return response(payment);
    }

    private PaymentResponse response(Payment payment) {
        return new PaymentResponse(payment.getId(), payment.getSession().getId(), payment.getAmount(),
                payment.getPaymentStatus(), payment.getPaymentMethod(), payment.getPaymentTime());
    }
}
