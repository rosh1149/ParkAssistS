package com.parkassist.detection.controller;

import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.detection.dto.DetectVehicleRequest;
import com.parkassist.detection.dto.DetectionEventResponse;
import com.parkassist.detection.dto.SecurityAlertResponse;
import com.parkassist.detection.service.DetectionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class DetectionController {

    private final DetectionService detectionService;

    public DetectionController(DetectionService detectionService) {
        this.detectionService = detectionService;
    }

    @PostMapping("/detection/events")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT')")
    public DetectionEventResponse ingestDetection(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody DetectVehicleRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return detectionService.processDetection(user.facilityId(), request, jwt.getSubject());
    }

    @PostMapping("/detection/simulate")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT')")
    public DetectionEventResponse simulateCameraRead(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody DetectVehicleRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return detectionService.processDetection(user.facilityId(), request, jwt.getSubject());
    }

    @GetMapping("/detection/events")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT')")
    public List<DetectionEventResponse> listRecentDetections(@AuthenticationPrincipal Jwt jwt) {
        return detectionService.getRecentDetections(AuthenticatedUser.from(jwt).facilityId());
    }

    @GetMapping("/detection/alerts")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT')")
    public List<SecurityAlertResponse> listAlerts(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false, defaultValue = "false") boolean unacknowledgedOnly) {
        return detectionService.getAlerts(AuthenticatedUser.from(jwt).facilityId(), unacknowledgedOnly);
    }

    @PostMapping("/detection/alerts/{alertId}/resolve")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT')")
    public SecurityAlertResponse resolveAlert(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID alertId) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return detectionService.resolveAlert(user.facilityId(), alertId, jwt.getSubject());
    }
}
