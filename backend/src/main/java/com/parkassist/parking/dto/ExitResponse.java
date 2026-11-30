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
        BigDecimal totalActualCharge
) {
    public ExitResponse(UUID sessionId, ParkingSessionStatus status, Instant exitTime, BigDecimal amountPaid) {
        this(sessionId, status, exitTime, amountPaid, BigDecimal.ZERO, amountPaid);
    }
}
