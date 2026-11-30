package com.parkassist.detection.dto;

import java.time.Instant;
import java.util.UUID;

public record SecurityAlertResponse(
        UUID id,
        String alertType,
        String licensePlate,
        String sensorId,
        String message,
        String severity,
        boolean resolved,
        Instant createdAt,
        Instant resolvedAt,
        String resolvedBy
) {}
