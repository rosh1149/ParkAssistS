package com.parkassist.detection.dto;

import com.parkassist.detection.entity.GateType;
import com.parkassist.detection.entity.SensorType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DetectVehicleRequest(
        @NotBlank @Size(max = 64) String sensorId,
        @NotNull SensorType sensorType,
        @NotNull GateType gateType,
        @NotBlank @Size(min = 2, max = 32) String licensePlate,
        Double confidence
) {
    public DetectVehicleRequest {
        if (confidence == null) {
            confidence = 0.95;
        }
    }
}
