package com.parkassist.parking.controller;

import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.common.api.MessageResponse;
import com.parkassist.parking.dto.BatchCreateSlotsResponse;
import com.parkassist.parking.dto.GenerateSlotsRequest;
import com.parkassist.parking.dto.ParkingAreaRequest;
import com.parkassist.parking.dto.ParkingAreaResponse;
import com.parkassist.parking.dto.ParkingFeatureRequest;
import com.parkassist.parking.dto.ParkingFeatureResponse;
import com.parkassist.parking.dto.ParkingSlotRequest;
import com.parkassist.parking.dto.ParkingSlotResponse;
import com.parkassist.parking.dto.SlotStatusHistoryResponse;
import com.parkassist.parking.dto.UpdateParkingSlotStatusRequest;
import com.parkassist.parking.entity.ParkingAreaStatus;
import com.parkassist.parking.entity.ParkingSlotStatus;
import com.parkassist.parking.service.ParkingAreaService;
import com.parkassist.parking.service.ParkingFeatureService;
import com.parkassist.parking.service.ParkingSlotService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class ParkingAdminController {

    private final ParkingAreaService areaService;
    private final ParkingSlotService slotService;
    private final ParkingFeatureService featureService;

    public ParkingAdminController(ParkingAreaService areaService, ParkingSlotService slotService, ParkingFeatureService featureService) {
        this.areaService = areaService;
        this.slotService = slotService;
        this.featureService = featureService;
    }

    @PostMapping("/parking-areas")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ParkingAreaResponse createArea(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ParkingAreaRequest request) {
        return areaService.create(AuthenticatedUser.from(jwt).facilityId(), request);
    }

    @GetMapping("/parking-areas")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT')")
    public List<ParkingAreaResponse> areas(@AuthenticationPrincipal Jwt jwt) {
        return areaService.list(AuthenticatedUser.from(jwt).facilityId());
    }

    @GetMapping("/parking-areas/{areaId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT')")
    public ParkingAreaResponse getArea(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID areaId) {
        return areaService.getById(AuthenticatedUser.from(jwt).facilityId(), areaId);
    }

    @PutMapping("/parking-areas/{areaId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ParkingAreaResponse updateArea(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID areaId, @Valid @RequestBody ParkingAreaRequest request) {
        return areaService.update(AuthenticatedUser.from(jwt).facilityId(), areaId, request);
    }

    @PostMapping("/parking-areas/{areaId}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ParkingAreaResponse deactivateArea(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID areaId) {
        return areaService.toggleStatus(AuthenticatedUser.from(jwt).facilityId(), areaId, ParkingAreaStatus.BLOCKED);
    }

    @PostMapping("/parking-areas/{areaId}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ParkingAreaResponse activateArea(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID areaId) {
        return areaService.toggleStatus(AuthenticatedUser.from(jwt).facilityId(), areaId, ParkingAreaStatus.AVAILABLE);
    }

    @DeleteMapping("/parking-areas/{areaId}")
    @PreAuthorize("hasRole('ADMIN')")
    public MessageResponse deleteArea(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID areaId) {
        areaService.delete(AuthenticatedUser.from(jwt).facilityId(), areaId);
        return new MessageResponse("Parking area deleted successfully.");
    }

    @PostMapping("/slots")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ParkingSlotResponse createSlot(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ParkingSlotRequest request) {
        return slotService.create(AuthenticatedUser.from(jwt).facilityId(), request);
    }

    @PostMapping("/slots/generate")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public BatchCreateSlotsResponse generateSlots(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GenerateSlotsRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return slotService.generateSlots(user.facilityId(), user.userId(), request);
    }

    @GetMapping("/slots")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT')")
    public List<ParkingSlotResponse> slots(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) UUID areaId, @RequestParam(required = false) ParkingSlotStatus status) {
        return slotService.list(AuthenticatedUser.from(jwt).facilityId(), areaId, status);
    }

    @PutMapping("/slots/{slotId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ParkingSlotResponse updateSlot(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID slotId, @Valid @RequestBody UpdateParkingSlotStatusRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return slotService.setStatus(user.facilityId(), user.userId(), slotId, request.status(), request.reason());
    }

    @GetMapping("/slots/{slotId}/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT')")
    public List<SlotStatusHistoryResponse> slotHistory(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID slotId) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return slotService.getHistory(user.facilityId(), slotId);
    }

    @PostMapping("/parking-features")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ParkingFeatureResponse createFeature(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ParkingFeatureRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return featureService.create(user.facilityId(), user.userId(), request);
    }

    @PutMapping("/parking-features/{featureId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ParkingFeatureResponse updateFeature(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID featureId,
                                                @Valid @RequestBody ParkingFeatureRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return featureService.update(user.facilityId(), user.userId(), featureId, request);
    }

    @DeleteMapping("/parking-features/{featureId}")
    @PreAuthorize("hasRole('ADMIN')")
    public MessageResponse deleteFeature(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID featureId) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        featureService.delete(user.facilityId(), user.userId(), featureId);
        return new MessageResponse("Feature deleted.");
    }

    @GetMapping("/parking-features")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT')")
    public List<ParkingFeatureResponse> features(@AuthenticationPrincipal Jwt jwt) {
        return featureService.list(AuthenticatedUser.from(jwt).facilityId());
    }
}
