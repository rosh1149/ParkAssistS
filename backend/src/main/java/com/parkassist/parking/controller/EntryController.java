package com.parkassist.parking.controller;

import com.parkassist.allocation.dto.AssignParkingRequest;
import com.parkassist.allocation.dto.AssignmentResponse;
import com.parkassist.allocation.service.AssignmentService;
import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.parking.dto.CreateVehicleRequest;
import com.parkassist.parking.dto.EntryResponse;
import com.parkassist.parking.dto.VehicleResponse;
import com.parkassist.parking.service.EntryService;
import com.parkassist.parking.service.VehicleService;
import com.parkassist.payment.entity.PaymentMethod;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasRole('STAFF_ENTRY')")
public class EntryController {

    private final VehicleService vehicleService;
    private final AssignmentService assignmentService;
    private final EntryService entryService;

    public EntryController(VehicleService vehicleService, AssignmentService assignmentService, EntryService entryService) {
        this.vehicleService = vehicleService;
        this.assignmentService = assignmentService;
        this.entryService = entryService;
    }

    @PostMapping("/vehicles")
    @ResponseStatus(HttpStatus.CREATED)
    public VehicleResponse createVehicle(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateVehicleRequest request) {
        return vehicleService.create(AuthenticatedUser.from(jwt).facilityId(), request);
    }

    @PostMapping("/parking/assign")
    @ResponseStatus(HttpStatus.CREATED)
    public AssignmentResponse assign(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AssignParkingRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return assignmentService.assign(user.facilityId(), user.userId(), request);
    }

    @PostMapping("/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    public EntryResponse createSession(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateSessionRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return entryService.createSession(user.facilityId(), user.userId(), request.assignmentId(), request.paymentMethod(), request.transactionReference());
    }

    @PostMapping("/parking/assignments/{assignmentId}/status")
    public AssignmentResponse assignment(@AuthenticationPrincipal Jwt jwt, @PathVariable java.util.UUID assignmentId) {
        return entryService.assignment(AuthenticatedUser.from(jwt).facilityId(), assignmentId);
    }

    /**
     * Converts a slot hold into a session. The entry time is always taken from the server clock; the request has no
     * time or duration fields. {@code paymentMethod} pays the pay-at-entry fee immediately when supplied.
     */
    public record CreateSessionRequest(@jakarta.validation.constraints.NotNull java.util.UUID assignmentId, PaymentMethod paymentMethod,
                                       @jakarta.validation.constraints.Size(max = 30) String transactionReference) {
    }
}
