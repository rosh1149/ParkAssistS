package com.parkassist.parking.dto;

import com.parkassist.parking.entity.ParkingSlotStatus;

import java.time.Instant;
import java.util.UUID;

public record SlotStatusHistoryResponse(
        UUID id,
        UUID slotId,
        ParkingSlotStatus previousStatus,
        ParkingSlotStatus newStatus,
        String reason,
        String changedByUsername,
        Instant changedAt
) {
}
