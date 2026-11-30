package com.parkassist.auth.controller;

import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.auth.dto.CreateStaffRequest;
import com.parkassist.auth.dto.StaffResponse;
import com.parkassist.auth.dto.UpdateStaffRequest;
import com.parkassist.auth.service.StaffService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/staff")
@PreAuthorize("hasRole('ADMIN')")
public class StaffController {

    private final StaffService staffService;

    public StaffController(StaffService staffService) {
        this.staffService = staffService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StaffResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateStaffRequest request) {
        return staffService.create(AuthenticatedUser.from(jwt).facilityId(), request);
    }

    @GetMapping
    public List<StaffResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return staffService.list(AuthenticatedUser.from(jwt).facilityId());
    }

    @PutMapping("/{userId}")
    public StaffResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId, @Valid @RequestBody UpdateStaffRequest request) {
        return staffService.update(AuthenticatedUser.from(jwt).facilityId(), userId, request);
    }
}
