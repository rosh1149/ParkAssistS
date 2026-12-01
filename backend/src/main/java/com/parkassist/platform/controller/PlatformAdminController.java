package com.parkassist.platform.controller;

import com.parkassist.platform.dto.PlatformDtos.*;
import com.parkassist.platform.service.FacilityAdminManagementService;
import com.parkassist.platform.service.PlatformActorResolver;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/platform/admins")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlatformAdminController {
    private final FacilityAdminManagementService service;
    private final PlatformActorResolver actors;

    public PlatformAdminController(FacilityAdminManagementService service, PlatformActorResolver actors) {
        this.service = service;
        this.actors = actors;
    }

    @GetMapping
    public PageResponse<FacilityAdminSummary> list(@RequestParam(required = false) String q, @RequestParam(required = false) UUID facilityId,
                                                   @RequestParam(required = false) Boolean active,
                                                   @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(q, facilityId, active, page, size);
    }

    @GetMapping("/{adminId}")
    public FacilityAdminDetail detail(@PathVariable UUID adminId) {
        return service.detail(adminId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FacilityAdminDetail create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateFacilityAdminRequest request) {
        return service.create(request, actors.resolve(jwt));
    }

    @PutMapping("/{adminId}/assignments")
    public FacilityAdminDetail assignments(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID adminId,
                                           @Valid @RequestBody UpdateAssignmentsRequest request) {
        return service.updateAssignments(adminId, request, actors.resolve(jwt));
    }

    @PostMapping("/{adminId}/status")
    public FacilityAdminDetail status(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID adminId, @Valid @RequestBody ChangeActiveRequest request) {
        return service.setActive(adminId, request.active(), request.reason(), actors.resolve(jwt));
    }
}
