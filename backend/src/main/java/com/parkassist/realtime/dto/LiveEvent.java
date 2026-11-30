package com.parkassist.realtime.dto;

import java.time.Instant;
import java.util.UUID;

public record LiveEvent(
        String type,
        UUID facilityId,
        Object payload,
        Instant timestamp
) {
    public static LiveEvent of(String type, UUID facilityId, Object payload) {
        return new LiveEvent(type, facilityId, payload, Instant.now());
    }
}
