package com.parkassist.platform.controller;

import com.parkassist.auth.dto.CreateInvitationRequest;
import com.parkassist.auth.dto.InvitationResponse;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.service.InvitationService;
import com.parkassist.platform.dto.PlatformDtos.PageResponse;
import com.parkassist.platform.service.PlatformActorResolver;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/platform/invitations")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlatformInvitationController {
    private final InvitationService service;
    private final PlatformActorResolver actors;

    public PlatformInvitationController(InvitationService service, PlatformActorResolver actors) {
        this.service = service;
        this.actors = actors;
    }

    @GetMapping
    public PageResponse<InvitationResponse> list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        Page<InvitationResponse> result = service.list(page, size);
        return new PageResponse<>(result.getContent(), result.getTotalElements(), result.getNumber(), result.getSize());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InvitationResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateInvitationRequest request) {
        User actor = actors.resolve(jwt);
        return service.create(request, actor.getUsername(), actor);
    }

    @PostMapping("/{id}/revoke")
    public InvitationResponse revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.revoke(id, actors.resolve(jwt));
    }
}
