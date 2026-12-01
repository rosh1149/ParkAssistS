package com.parkassist.reporting.controller;

import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.parking.dto.ParkingAreaResponse;
import com.parkassist.parking.service.ParkingAreaService;
import com.parkassist.reporting.dto.FacilitySummaryResponse;
import com.parkassist.reporting.dto.LiveAvailabilityResponse;
import com.parkassist.reporting.service.ReportService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
public class AvailabilityController {

    private final ReportService reportService;
    private final ParkingAreaService areaService;

    private final com.parkassist.facility.repository.FacilityRepository facilityRepository;

    public AvailabilityController(ReportService reportService, ParkingAreaService areaService,
                                 com.parkassist.facility.repository.FacilityRepository facilityRepository) {
        this.reportService = reportService;
        this.areaService = areaService;
        this.facilityRepository = facilityRepository;
    }

    @GetMapping("/availability")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT')")
    public LiveAvailabilityResponse getLiveAvailability(@AuthenticationPrincipal Jwt jwt) {
        UUID facilityId = AuthenticatedUser.from(jwt).facilityId();
        FacilitySummaryResponse summary = reportService.summary(facilityId);
        List<ParkingAreaResponse> areas = areaService.list(facilityId);
        return new LiveAvailabilityResponse(summary, areas, Instant.now());
    }

    @GetMapping("/availability/public/{facilityId}")
    public LiveAvailabilityResponse getPublicLiveAvailability(@PathVariable UUID facilityId) {
        // Only facilities that are open to the public are discoverable.
        if (facilityRepository.findById(facilityId).filter(com.parkassist.facility.entity.Facility::isOperational).isEmpty()) {
            throw new com.parkassist.common.exception.ResourceNotFoundException("Facility not found");
        }
        FacilitySummaryResponse summary = reportService.summary(facilityId);
        List<ParkingAreaResponse> areas = areaService.list(facilityId);
        return new LiveAvailabilityResponse(summary, areas, Instant.now());
    }
}
