package com.parkassist.parking.dto;

import com.parkassist.parking.entity.FeatureCategory;
import com.parkassist.parking.entity.FeatureStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/** Create or replace a facility feature. Older clients may send only {@code featureName}. */
public record ParkingFeatureRequest(
        @NotBlank @Size(max = 80) String featureName,
        FeatureCategory category,
        @Size(max = 500) String description,
        FeatureStatus status,
        Map<String, Object> attributes,
        @Valid @Size(max = 50) List<FeatureLocationRequest> locations
) {
    /** JSON binding always uses this canonical constructor. */
    @com.fasterxml.jackson.annotation.JsonCreator
    public ParkingFeatureRequest {
    }

    public ParkingFeatureRequest(String featureName) {
        this(featureName, null, null, null, null, null);
    }
}
