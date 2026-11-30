package com.parkassist.parking.dto;

import com.parkassist.parking.entity.ParkingSessionStatus;
import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.payment.dto.PaymentResponse;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.ticket.dto.TicketResponse;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Everything printed on the entry ticket, all taken from server-side records. */
public record EntryResponse(
        UUID sessionId,
        ParkingSessionStatus status,
        Instant entryTime,
        UUID areaId,
        UUID slotId,
        TicketResponse ticket,
        PaymentTiming paymentTiming,
        BigDecimal entryFee,
        PaymentResponse payment,
        String facilityName,
        String areaName,
        String slotNumber,
        String licensePlate,
        VehicleCategory vehicleCategory,
        boolean electric,
        String tariff,
        String requestedFeature,
        List<String> featureLocations
) {
}
