package com.parkassist.ticket.controller;

import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.parking.service.ExitService;
import com.parkassist.ticket.dto.ActiveSessionResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tickets")
@PreAuthorize("hasRole('STAFF_EXIT')")
public class TicketController {

    private final ExitService exitService;

    public TicketController(ExitService exitService) {
        this.exitService = exitService;
    }

    @GetMapping("/search")
    public ActiveSessionResponse searchByLicensePlate(@AuthenticationPrincipal Jwt jwt, @RequestParam String licensePlate) {
        return exitService.findByLicensePlate(AuthenticatedUser.from(jwt).facilityId(), licensePlate);
    }

    @GetMapping("/{ticketNumber}")
    public ActiveSessionResponse byTicket(@AuthenticationPrincipal Jwt jwt, @PathVariable String ticketNumber) {
        return exitService.findByTicket(AuthenticatedUser.from(jwt).facilityId(), ticketNumber);
    }
}
