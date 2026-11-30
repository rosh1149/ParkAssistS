package com.parkassist.parking.dto;

import com.parkassist.parking.entity.ParkingSessionStatus;
import com.parkassist.payment.dto.PaymentResponse;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.ticket.dto.TicketResponse;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record EntryResponse(
        UUID sessionId,
        ParkingSessionStatus status,
        Instant entryTime,
        UUID areaId,
        UUID slotId,
        TicketResponse ticket,
        PaymentTiming paymentTiming,
        BigDecimal entryFee,
        PaymentResponse payment
) {
    public EntryResponse(UUID sessionId, ParkingSessionStatus status, Instant entryTime, UUID areaId, UUID slotId, TicketResponse ticket) {
        this(sessionId, status, entryTime, areaId, slotId, ticket, PaymentTiming.PAY_AT_EXIT, null, null);
    }

    public EntryResponse(UUID sessionId, ParkingSessionStatus status, Instant entryTime, UUID areaId, UUID slotId, TicketResponse ticket, PaymentTiming paymentTiming, BigDecimal entryFee) {
        this(sessionId, status, entryTime, areaId, slotId, ticket, paymentTiming, entryFee, null);
    }
}
