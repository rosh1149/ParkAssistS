package com.parkassist.facility.controller;

import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.facility.dto.FacilityResponse;
import com.parkassist.facility.dto.UpdateFacilityRequest;
import com.parkassist.facility.service.FacilityService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/facilities/me")
public class FacilityController {

    private final FacilityService facilityService;

    public FacilityController(FacilityService facilityService) {
        this.facilityService = facilityService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT')")
    public FacilityResponse get(@AuthenticationPrincipal Jwt jwt) {
        return facilityService.getFacility(AuthenticatedUser.from(jwt).facilityId());
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public FacilityResponse update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateFacilityRequest request) {
        return facilityService.updateFacility(AuthenticatedUser.from(jwt).facilityId(), request);
    }
}
