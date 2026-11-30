package com.parkassist.detection.service;

import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.audit.service.AuditService;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.detection.dto.DetectVehicleRequest;
import com.parkassist.detection.dto.DetectionEventResponse;
import com.parkassist.detection.dto.SecurityAlertResponse;
import com.parkassist.detection.entity.DetectionStatus;
import com.parkassist.detection.entity.GateType;
import com.parkassist.detection.entity.PhysicalDetectionEvent;
import com.parkassist.detection.entity.SecurityAlert;
import com.parkassist.detection.repository.PhysicalDetectionEventRepository;
import com.parkassist.detection.repository.SecurityAlertRepository;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.parking.entity.ParkingSession;
import com.parkassist.parking.entity.ParkingSessionStatus;
import com.parkassist.parking.repository.ParkingSessionRepository;
import com.parkassist.realtime.service.LiveAvailabilityPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class DetectionService {

    private final PhysicalDetectionEventRepository detectionRepository;
    private final SecurityAlertRepository alertRepository;
    private final FacilityRepository facilityRepository;
    private final ParkingSessionRepository sessionRepository;
    private final com.parkassist.auth.repository.UserRepository userRepository;
    private final LiveAvailabilityPublisher livePublisher;
    private final AuditService auditService;

    public DetectionService(PhysicalDetectionEventRepository detectionRepository,
                            SecurityAlertRepository alertRepository,
                            FacilityRepository facilityRepository,
                            ParkingSessionRepository sessionRepository,
                            com.parkassist.auth.repository.UserRepository userRepository,
                            LiveAvailabilityPublisher livePublisher,
                            AuditService auditService) {
        this.detectionRepository = detectionRepository;
        this.alertRepository = alertRepository;
        this.facilityRepository = facilityRepository;
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.livePublisher = livePublisher;
        this.auditService = auditService;
    }

    @Transactional
    public DetectionEventResponse processDetection(UUID facilityId, DetectVehicleRequest request, String detectedBy) {
        Facility facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));

        String normalizedPlate = request.licensePlate().trim().toUpperCase();
        DetectionStatus status = DetectionStatus.VERIFIED;
        String notes = "";

        if (request.gateType() == GateType.EXIT) {
            // Check if active session exists in facility
            Optional<ParkingSession> activeSessionOpt = sessionRepository
                    .findFirstByFacilityIdAndVehicleLicensePlateIgnoreCaseAndStatus(facilityId, normalizedPlate, ParkingSessionStatus.ACTIVE);

            if (activeSessionOpt.isPresent()) {
                ParkingSession session = activeSessionOpt.get();
                // Active session exists without checkout: UNAUTHORIZED EXIT!
                status = DetectionStatus.UNAUTHORIZED_EXIT;
                String ticketNum = session.getTicket() != null ? session.getTicket().getTicketNumber() : "N/A";
                notes = String.format("Vehicle %s detected at Exit Gate (%s) without checkout! Active Ticket: %s",
                        normalizedPlate, request.sensorId(), ticketNum);

                SecurityAlert alert = alertRepository.save(new SecurityAlert(
                        facility, "UNAUTHORIZED_EXIT", normalizedPlate, request.sensorId(), notes, "HIGH"
                ));

                SecurityAlertResponse alertResponse = toAlertResponse(alert);
                livePublisher.publishAlert(facilityId, alertResponse);

                com.parkassist.auth.entity.User actor = detectedBy != null
                        ? userRepository.findByUsername(detectedBy).filter(u -> u.getFacility().getId().equals(facilityId)).orElse(null)
                        : null;
                if (actor != null) {
                    auditService.record(facility, actor, AuditActionType.STATUS_CHANGED, null, null,
                            "SECURITY ALERT: Unauthorized exit detected for vehicle " + normalizedPlate);
                }
            } else {
                // Check if vehicle has any session in the facility
                var allSessions = sessionRepository.findAllByFacilityIdAndVehicleLicensePlateIgnoreCaseAndStatus(
                        facilityId, normalizedPlate, ParkingSessionStatus.COMPLETED);
                if (!allSessions.isEmpty()) {
                    status = DetectionStatus.VERIFIED;
                    notes = "Authorized exit. Valid checkout completed.";
                } else {
                    // Unregistered vehicle at exit
                    status = DetectionStatus.UNAUTHORIZED_EXIT;
                    notes = String.format("Vehicle %s detected at Exit Gate (%s) with no recorded entry session in facility!",
                            normalizedPlate, request.sensorId());

                    SecurityAlert alert = alertRepository.save(new SecurityAlert(
                            facility, "UNREGISTERED_VEHICLE", normalizedPlate, request.sensorId(), notes, "HIGH"
                    ));
                    livePublisher.publishAlert(facilityId, toAlertResponse(alert));
                }
            }
        } else if (request.gateType() == GateType.ENTRY) {
            Optional<ParkingSession> existingSessionOpt = sessionRepository
                    .findFirstByFacilityIdAndVehicleLicensePlateIgnoreCaseAndStatus(facilityId, normalizedPlate, ParkingSessionStatus.ACTIVE);

            if (existingSessionOpt.isPresent()) {
                ParkingSession session = existingSessionOpt.get();
                status = DetectionStatus.ANOMALY;
                notes = String.format("Vehicle %s already has active session (Ticket: %s) in facility!",
                        normalizedPlate, session.getTicket() != null ? session.getTicket().getTicketNumber() : "N/A");

                SecurityAlert alert = alertRepository.save(new SecurityAlert(
                        facility, "DUPLICATE_ENTRY", normalizedPlate, request.sensorId(), notes, "MEDIUM"
                ));
                livePublisher.publishAlert(facilityId, toAlertResponse(alert));
            } else {
                status = DetectionStatus.VERIFIED;
                notes = "Vehicle arrived at entry gate. Physical detection verified.";
            }
        }

        PhysicalDetectionEvent event = detectionRepository.save(new PhysicalDetectionEvent(
                facility, request.sensorId(), request.sensorType(), request.gateType(),
                normalizedPlate, request.confidence(), status, notes
        ));

        DetectionEventResponse response = toEventResponse(event);
        livePublisher.publishDetection(facilityId, response);
        return response;
    }

    @Transactional(readOnly = true)
    public List<SecurityAlertResponse> getAlerts(UUID facilityId, boolean unacknowledgedOnly) {
        List<SecurityAlert> alerts = unacknowledgedOnly
                ? alertRepository.findAllByFacilityIdAndResolvedFalseOrderByCreatedAtDesc(facilityId)
                : alertRepository.findAllByFacilityIdOrderByCreatedAtDesc(facilityId);
        return alerts.stream().map(this::toAlertResponse).toList();
    }

    @Transactional
    public SecurityAlertResponse resolveAlert(UUID facilityId, UUID alertId, String username) {
        SecurityAlert alert = alertRepository.findByIdAndFacilityId(alertId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Security alert not found"));
        alert.resolve(username);
        return toAlertResponse(alert);
    }

    @Transactional(readOnly = true)
    public List<DetectionEventResponse> getRecentDetections(UUID facilityId) {
        return detectionRepository.findTop20ByFacilityIdOrderByDetectedAtDesc(facilityId)
                .stream().map(this::toEventResponse).toList();
    }

    private DetectionEventResponse toEventResponse(PhysicalDetectionEvent e) {
        return new DetectionEventResponse(
                e.getId(), e.getSensorId(), e.getSensorType(), e.getGateType(),
                e.getLicensePlate(), e.getConfidence(), e.getStatus(), e.getNotes(), e.getDetectedAt()
        );
    }

    private SecurityAlertResponse toAlertResponse(SecurityAlert a) {
        return new SecurityAlertResponse(
                a.getId(), a.getAlertType(), a.getLicensePlate(), a.getSensorId(),
                a.getMessage(), a.getSeverity(), a.isResolved(), a.getCreatedAt(),
                a.getResolvedAt(), a.getResolvedBy()
        );
    }
}
