package com.parkassist.payment.dto;

import com.parkassist.payment.entity.Payment;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID id,
        UUID sessionId,
        BigDecimal amount,
        PaymentStatus paymentStatus,
        PaymentMethod paymentMethod,
        Instant paymentTime,
        String transactionReference,
        String recordedBy,
        String verifiedBy,
        Instant verifiedAt,
        String verificationNote,
        String ticketNumber,
        String licensePlate
) {
    public PaymentResponse(UUID id, UUID sessionId, BigDecimal amount, PaymentStatus paymentStatus,
                           PaymentMethod paymentMethod, Instant paymentTime) {
        this(id, sessionId, amount, paymentStatus, paymentMethod, paymentTime, null, null, null, null, null, null, null);
    }

    public static PaymentResponse from(Payment payment) {
        var session = payment.getSession();
        return new PaymentResponse(payment.getId(), session.getId(), payment.getAmount(), payment.getPaymentStatus(),
                payment.getPaymentMethod(), payment.getPaymentTime(), payment.getTransactionReference(),
                payment.getRecordedBy() == null ? null : payment.getRecordedBy().getName(),
                payment.getVerifiedBy() == null ? null : payment.getVerifiedBy().getName(),
                payment.getVerifiedAt(), payment.getVerificationNote(),
                session.getTicket().getTicketNumber(), session.getVehicle().getLicensePlate());
    }
}
