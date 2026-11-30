package com.parkassist.parking.dto;

import com.parkassist.parking.entity.ParkingSlotStatus;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record ParkingSlotResponse(
        UUID id,
        UUID areaId,
        String slotNumber,
        ParkingSlotStatus status,
        Instant heldUntil,
        boolean supportsEv,
        Set<String> features,
        String blockedReason
) {
    public ParkingSlotResponse(UUID id, UUID areaId, String slotNumber, ParkingSlotStatus status, Instant heldUntil, boolean supportsEv, Set<String> features) {
        this(id, areaId, slotNumber, status, heldUntil, supportsEv, features, null);
    }
}
