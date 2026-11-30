package com.parkassist.parking.dto;

import com.parkassist.parking.entity.ParkingSlotStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateParkingSlotStatusRequest(
        @NotNull ParkingSlotStatus status,
        @Size(max = 255) String reason
) {
    public UpdateParkingSlotStatusRequest(ParkingSlotStatus status) {
        this(status, null);
    }
}
