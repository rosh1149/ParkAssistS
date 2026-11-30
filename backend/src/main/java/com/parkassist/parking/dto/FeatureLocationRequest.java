package com.parkassist.parking.dto;

import com.parkassist.parking.entity.FeatureLocationStatus;
import jakarta.validation.constraints.Size;

import java.util.Map;
import java.util.UUID;

public record FeatureLocationRequest(
        @Size(max = 40) String identifier,
        UUID areaId,
        @Size(max = 40) String floorLevel,
        @Size(max = 60) String zone,
        @Size(max = 60) String slotReference,
        @Size(max = 255) String description,
        FeatureLocationStatus status,
        Map<String, Object> attributes
) {
}
