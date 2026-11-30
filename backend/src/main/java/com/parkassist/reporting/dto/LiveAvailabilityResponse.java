package com.parkassist.reporting.dto;

import com.parkassist.parking.dto.ParkingAreaResponse;

import java.time.Instant;
import java.util.List;

public record LiveAvailabilityResponse(
        FacilitySummaryResponse facilitySummary,
        List<ParkingAreaResponse> areas,
        Instant timestamp
) {}
