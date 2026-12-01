package com.parkassist.parking.dto;

import com.parkassist.parking.entity.FeatureCategory;
import com.parkassist.parking.entity.FeatureLocationStatus;
import com.parkassist.parking.entity.FeatureStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ParkingFeatureResponse(
        UUID id,
        String featureName,
        FeatureCategory category,
        String description,
        FeatureStatus status,
        Map<String, Object> attributes,
        List<Location> locations,
        long availableLocations,
        Instant updatedAt
) {
    public record Location(UUID id, String identifier, UUID areaId, String areaName, String floorLevel, String zone,
                           String slotReference, String description, FeatureLocationStatus status,
                           Map<String, Object> attributes, String position) {
    }
}
