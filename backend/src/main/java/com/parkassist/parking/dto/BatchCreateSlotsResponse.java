package com.parkassist.parking.dto;

import java.util.List;

public record BatchCreateSlotsResponse(
        int createdCount,
        List<ParkingSlotResponse> slots
) {
}
