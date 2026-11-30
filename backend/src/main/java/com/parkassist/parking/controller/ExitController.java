package com.parkassist.parking.controller;

import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.parking.dto.ExitRequest;
import com.parkassist.parking.dto.ExitResponse;
import com.parkassist.parking.dto.OverrideExitRequest;
import com.parkassist.parking.service.ExitService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class ExitController {
    private final ExitService exitService;

    public ExitController(ExitService exitService) {
        this.exitService = exitService;
    }

    @PostMapping("/sessions/{sessionId}/exit")
    @PreAuthorize("hasRole('STAFF_EXIT')")
    public ExitResponse complete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId, @Valid @RequestBody ExitRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return exitService.complete(user.facilityId(), user.userId(), sessionId, request.paymentId(), request.paymentMethod());
    }

    /** Administrator-authorised exit with an unpaid balance. The waived amount and reason are audited. */
    @PostMapping("/sessions/{sessionId}/override-exit")
    @PreAuthorize("hasRole('ADMIN')")
    public ExitResponse overrideExit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId,
                                     @Valid @RequestBody OverrideExitRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return exitService.overrideExit(user.facilityId(), user.userId(), sessionId, request.reason());
    }
}
