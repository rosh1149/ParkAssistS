package com.parkassist.parking.dto;

import com.parkassist.parking.entity.ParkingSessionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ExitResponse(
        UUID sessionId,
        ParkingSessionStatus status,
        Instant exitTime,
        BigDecimal amountPaid,
        BigDecimal refundAmount,
        BigDecimal totalActualCharge,
        String ticketNumber,
        String licensePlate,
        Instant entryTime,
        long durationMinutes,
        BigDecimal waivedAmount,
        boolean overridden
) {
}
