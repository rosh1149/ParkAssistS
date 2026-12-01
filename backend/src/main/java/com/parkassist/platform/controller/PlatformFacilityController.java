package com.parkassist.platform.controller;

import com.parkassist.facility.dto.FacilityDetails;
import com.parkassist.facility.entity.FacilityStatus;
import com.parkassist.facility.entity.FacilityType;
import com.parkassist.platform.dto.PlatformDtos.*;
import com.parkassist.platform.service.PlatformActorResolver;
import com.parkassist.platform.service.PlatformFacilityService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/platform/facilities")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlatformFacilityController {
    private final PlatformFacilityService service;
    private final PlatformActorResolver actors;

    public PlatformFacilityController(PlatformFacilityService service, PlatformActorResolver actors) {
        this.service = service;
        this.actors = actors;
    }

    @GetMapping
    public PageResponse<FacilitySummary> list(@RequestParam(required = false) String q, @RequestParam(required = false) FacilityType type,
                                              @RequestParam(required = false) String city, @RequestParam(required = false) String state,
                                              @RequestParam(required = false) FacilityStatus status, @RequestParam(required = false) String sort,
                                              @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(q, type, city, state, status, sort, page, size);
    }

    @GetMapping("/filters")
    public FacilityFilterOptions filters() {
        return service.filterOptions();
    }

    @GetMapping("/{facilityId}")
    public FacilityDetail detail(@PathVariable UUID facilityId) {
        return service.detail(facilityId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FacilityDetail register(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RegisterFacilityRequest request) {
        return service.register(request, actors.resolve(jwt));
    }

    @PutMapping("/{facilityId}")
    public FacilityDetail update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID facilityId, @Valid @RequestBody FacilityDetails request) {
        return service.update(facilityId, request, actors.resolve(jwt));
    }

    @PostMapping("/{facilityId}/status")
    public FacilitySummary changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID facilityId,
                                        @Valid @RequestBody ChangeFacilityStatusRequest request) {
        return service.changeStatus(facilityId, request.status(), request.reason(), actors.resolve(jwt));
    }
}
