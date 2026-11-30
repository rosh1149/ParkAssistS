package com.parkassist.ticket.dto;

import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.entity.PaymentStatus;
import com.parkassist.pricing.entity.PaymentTiming;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ActiveSessionResponse(
        UUID sessionId,
        String ticketNumber,
        String licensePlate,
        Instant entryTime,
        BigDecimal calculatedCharge,
        PaymentTiming paymentTiming,
        UUID paymentId,
        PaymentStatus paymentStatus,
        PaymentMethod paymentMethod,
        BigDecimal paidAmount,
        BigDecimal balanceDue,
        BigDecimal refundDue,
        Integer estimatedDurationMinutes,
        Long actualDurationMinutes
) {
    public ActiveSessionResponse(
            UUID sessionId,
            String ticketNumber,
            String licensePlate,
            Instant entryTime,
            BigDecimal calculatedCharge,
            PaymentTiming paymentTiming,
            UUID paymentId,
            PaymentStatus paymentStatus,
            PaymentMethod paymentMethod,
            BigDecimal paidAmount
    ) {
        this(
                sessionId,
                ticketNumber,
                licensePlate,
                entryTime,
                calculatedCharge,
                paymentTiming,
                paymentId,
                paymentStatus,
                paymentMethod,
                paidAmount,
                paymentTiming == PaymentTiming.PAY_AT_ENTRY && paidAmount != null
                        ? calculatedCharge.subtract(paidAmount).max(BigDecimal.ZERO)
                        : calculatedCharge,
                paymentTiming == PaymentTiming.PAY_AT_ENTRY && paidAmount != null && paidAmount.compareTo(calculatedCharge) > 0
                        ? paidAmount.subtract(calculatedCharge)
                        : BigDecimal.ZERO,
                null,
                null
        );
    }

    public ActiveSessionResponse(UUID sessionId, String ticketNumber, String licensePlate, Instant entryTime, BigDecimal calculatedCharge) {
        this(sessionId, ticketNumber, licensePlate, entryTime, calculatedCharge, PaymentTiming.PAY_AT_EXIT, null, null, null, null);
    }
}
