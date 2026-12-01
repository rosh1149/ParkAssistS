package com.parkassist.ticket.dto;

import com.parkassist.parking.entity.ParkingSessionStatus;
import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.payment.dto.PaymentResponse;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.entity.PaymentStatus;
import com.parkassist.pricing.entity.PaymentTiming;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Exit-console view of a session: server-recorded entry time, server-calculated duration and charge,
 * what has been paid or is pending, and whether the vehicle may leave.
 */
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
        Long actualDurationMinutes,
        ParkingSessionStatus status,
        VehicleCategory vehicleCategory,
        boolean electric,
        String areaName,
        String slotNumber,
        Instant serverTime,
        BigDecimal pendingAmount,
        BigDecimal outstandingAmount,
        boolean exitAllowed,
        String exitBlockedReason,
        String tariff,
        List<PaymentResponse> payments
) {
}
