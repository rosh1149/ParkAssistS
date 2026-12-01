package com.parkassist.payment.service;

import com.parkassist.parking.entity.ParkingSession;
import com.parkassist.payment.entity.Payment;
import com.parkassist.payment.entity.PaymentStatus;
import com.parkassist.payment.repository.PaymentRepository;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.pricing.entity.PricingModel;
import com.parkassist.pricing.entity.PricingRule;
import com.parkassist.pricing.service.PricingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Single source of truth for "what does this parking session owe right now".
 *
 * <p>Entry tickets, exit lookups, payment collection, exit completion and reports all use this service so the
 * duration and fee shown to staff always match what is charged and what reports total up.
 *
 * <p>Rules:
 * <ul>
 *   <li>The charge is calculated from the server-recorded entry time to the server clock.</li>
 *   <li>Pay-at-entry sessions are charged the minimum chargeable period at entry. The actual stay is re-priced at
 *       exit and any difference is collected then.</li>
 *   <li>A grace period after a full settlement keeps the price stable while the vehicle drives to the barrier.</li>
 *   <li>PENDING payments (unverified bank transfers) never count as paid.</li>
 * </ul>
 */
@Service
public class SessionChargeService {
    public static final Duration EXIT_GRACE_PERIOD = Duration.ofMinutes(15);

    private final PricingService pricingService;
    private final PaymentRepository paymentRepository;

    public SessionChargeService(PricingService pricingService, PaymentRepository paymentRepository) {
        this.pricingService = pricingService;
        this.paymentRepository = paymentRepository;
    }

    @Transactional(readOnly = true)
    public ChargeQuote quote(ParkingSession session, Instant now) {
        return quote(session, paymentRepository.findAllBySessionIdOrderByPaymentTimeAsc(session.getId()), now);
    }

    @Transactional(readOnly = true)
    public ChargeQuote quote(ParkingSession session, List<Payment> payments, Instant now) {
        UUID facilityId = session.getFacility().getId();
        PricingRule rule = pricingService.effectiveRule(facilityId, session.getArea().getId(),
                session.getVehicle().getCategory(), session.getVehicle().isElectric());
        Instant end = session.getExitTime() != null ? session.getExitTime() : now;
        Duration stay = nonNegative(Duration.between(session.getEntryTime(), end));

        BigDecimal completed = sum(payments, PaymentStatus.COMPLETED);
        BigDecimal refunded = sum(payments, PaymentStatus.REFUNDED);
        BigDecimal pending = sum(payments, PaymentStatus.PENDING);
        BigDecimal netPaid = completed.subtract(refunded);

        BigDecimal charge;
        if (session.getFinalCharge() != null) {
            charge = session.getFinalCharge();
        } else {
            charge = price(session, stay);
            Instant lastSettlement = payments.stream()
                    .filter(payment -> payment.getPaymentStatus() == PaymentStatus.COMPLETED)
                    .map(this::settledAt)
                    .max(Comparator.naturalOrder()).orElse(null);
            if (lastSettlement != null && !end.isAfter(lastSettlement.plus(EXIT_GRACE_PERIOD))) {
                BigDecimal chargeAtSettlement = price(session, nonNegative(Duration.between(session.getEntryTime(), lastSettlement)));
                if (netPaid.compareTo(chargeAtSettlement) >= 0 && charge.compareTo(chargeAtSettlement) > 0) {
                    charge = chargeAtSettlement;
                }
            }
        }

        BigDecimal outstanding = charge.subtract(netPaid);
        BigDecimal balanceDue = outstanding.subtract(pending).max(BigDecimal.ZERO);
        BigDecimal refundDue = rule.getPaymentTiming() == PaymentTiming.PAY_AT_ENTRY && outstanding.signum() < 0
                ? outstanding.abs() : BigDecimal.ZERO;
        long billedMinutes = Math.max(1, (stay.getSeconds() + 59) / 60);
        return new ChargeQuote(rule, charge, billedMinutes, end, completed, refunded, pending, netPaid,
                outstanding.max(BigDecimal.ZERO), balanceDue, refundDue);
    }

    /** Fee charged up front for pay-at-entry sessions: the minimum chargeable period. */
    @Transactional(readOnly = true)
    public BigDecimal entryFee(UUID facilityId, UUID areaId, com.parkassist.parking.entity.VehicleCategory category, boolean electric) {
        return pricingService.calculate(facilityId, areaId, category, electric, Duration.ZERO);
    }

    /** Human-readable tariff, e.g. "₹20.00 + ₹10.00/hour". */
    public static String describe(PricingRule rule) {
        return switch (rule.getPricingModel()) {
            case FLAT -> "Flat " + rupees(rule.getBaseRate()) + " per visit";
            case HOURLY -> (rule.getBaseRate() != null && rule.getBaseRate().signum() > 0 ? rupees(rule.getBaseRate()) + " + " : "")
                    + rupees(rule.getHourlyRate()) + "/hour";
            case DAILY -> rupees(rule.getBaseRate()) + "/day";
            case SLAB -> "Duration slabs from " + rupees(rule.getBaseRate());
        } + (rule.getPaymentTiming() == PaymentTiming.PAY_AT_ENTRY ? " · pay at entry" : " · pay at exit");
    }

    private static String rupees(BigDecimal value) {
        return "₹" + (value == null ? "0.00" : value.setScale(2, RoundingMode.HALF_UP).toPlainString());
    }

    private BigDecimal price(ParkingSession session, Duration stay) {
        return pricingService.calculate(session.getFacility().getId(), session.getArea().getId(),
                session.getVehicle().getCategory(), session.getVehicle().isElectric(), stay);
    }

    private Instant settledAt(Payment payment) {
        return payment.getVerifiedAt() != null ? payment.getVerifiedAt() : payment.getPaymentTime();
    }

    private static Duration nonNegative(Duration duration) {
        return duration.isNegative() ? Duration.ZERO : duration;
    }

    private static BigDecimal sum(List<Payment> payments, PaymentStatus status) {
        return payments.stream().filter(payment -> payment.getPaymentStatus() == status)
                .map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public record ChargeQuote(
            PricingRule rule,
            BigDecimal charge,
            long billedMinutes,
            Instant pricedAt,
            BigDecimal completedAmount,
            BigDecimal refundedAmount,
            BigDecimal pendingAmount,
            BigDecimal netPaid,
            BigDecimal outstanding,
            BigDecimal balanceDue,
            BigDecimal refundDue
    ) {
        public boolean settled() {
            return outstanding.signum() <= 0;
        }

        public PaymentTiming paymentTiming() {
            return rule.getPaymentTiming();
        }

        public boolean isSlab() {
            return rule.getPricingModel() == PricingModel.SLAB;
        }
    }
}
