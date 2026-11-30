package com.parkassist.parking.dto;

import com.parkassist.parking.entity.ParkingAreaStatus;
import com.parkassist.parking.entity.ParkingAreaType;

import java.util.Set;
import java.util.UUID;

public record ParkingAreaResponse(
        UUID id,
        String name,
        ParkingAreaType areaType,
        Integer maxCapacity,
        int currentOccupancy,
        Integer availableCapacity,
        ParkingAreaStatus status,
        boolean supportsEv,
        Set<String> features,
        double utilizationPercentage,
        int totalSpaces,
        int occupiedSpaces,
        int heldSpaces,
        int blockedSpaces
) {
    public ParkingAreaResponse(
            UUID id,
            String name,
            ParkingAreaType areaType,
            Integer maxCapacity,
            int currentOccupancy,
            Integer availableCapacity,
            ParkingAreaStatus status,
            boolean supportsEv,
            Set<String> features
    ) {
        this(
                id,
                name,
                areaType,
                maxCapacity,
                currentOccupancy,
                availableCapacity,
                status,
                supportsEv,
                features,
                maxCapacity != null && maxCapacity > 0 ? Math.round(((double) currentOccupancy / maxCapacity) * 1000.0) / 10.0 : 0.0,
                maxCapacity != null ? maxCapacity : 0,
                currentOccupancy,
                0,
                0
        );
    }
}
