package com.parkassist.allocation.controller;

import com.parkassist.allocation.dto.AllocationRequest;
import com.parkassist.allocation.dto.AllocationResponse;
import com.parkassist.allocation.service.AllocationService;
import com.parkassist.auth.dto.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AllocationController {

    private final AllocationService allocationService;

    public AllocationController(AllocationService allocationService) {
        this.allocationService = allocationService;
    }

    @PostMapping("/parking/recommend")
    @PreAuthorize("hasRole('STAFF_ENTRY')")
    public AllocationResponse recommend(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AllocationRequest request) {
        return allocationService.recommend(AuthenticatedUser.from(jwt).facilityId(), request);
    }
}
