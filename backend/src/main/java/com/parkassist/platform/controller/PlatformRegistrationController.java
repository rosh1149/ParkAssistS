package com.parkassist.platform.controller;

import com.parkassist.platform.dto.PlatformDtos.*;
import com.parkassist.platform.entity.RegistrationStatus;
import com.parkassist.platform.service.PlatformActorResolver;
import com.parkassist.platform.service.RegistrationReviewService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/platform/registrations")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlatformRegistrationController {
    private final RegistrationReviewService service;
    private final PlatformActorResolver actors;

    public PlatformRegistrationController(RegistrationReviewService service, PlatformActorResolver actors) {
        this.service = service;
        this.actors = actors;
    }

    @GetMapping
    public PageResponse<RegistrationResponse> list(@RequestParam(required = false) RegistrationStatus status,
                                                   @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(status, page, size);
    }

    @GetMapping("/{id}")
    public RegistrationResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping("/{id}/approve")
    public RegistrationResponse approve(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                       @Valid @RequestBody(required = false) ReviewDecisionRequest request) {
        return service.approve(id, request == null ? null : request.note(), actors.resolve(jwt));
    }

    @PostMapping("/{id}/reject")
    public RegistrationResponse reject(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody RejectRequest request) {
        return service.reject(id, request.reason(), actors.resolve(jwt));
    }
}
