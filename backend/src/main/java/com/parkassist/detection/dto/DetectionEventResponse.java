package com.parkassist.detection.dto;

import com.parkassist.detection.entity.DetectionStatus;
import com.parkassist.detection.entity.GateType;
import com.parkassist.detection.entity.SensorType;

import java.time.Instant;
import java.util.UUID;

public record DetectionEventResponse(
        UUID id,
        String sensorId,
        SensorType sensorType,
        GateType gateType,
        String licensePlate,
        double confidence,
        DetectionStatus status,
        String notes,
        Instant detectedAt
) {}
