package com.parkassist.realtime.service;

import com.parkassist.detection.dto.DetectionEventResponse;
import com.parkassist.detection.dto.SecurityAlertResponse;
import com.parkassist.parking.dto.ParkingAreaResponse;
import com.parkassist.parking.service.ParkingAreaService;
import com.parkassist.realtime.dto.LiveEvent;
import com.parkassist.realtime.handler.LiveAvailabilityWebSocketHandler;
import com.parkassist.reporting.dto.FacilitySummaryResponse;
import com.parkassist.reporting.dto.LiveAvailabilityResponse;
import com.parkassist.reporting.service.ReportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class LiveAvailabilityPublisher {

    private static final Logger log = LoggerFactory.getLogger(LiveAvailabilityPublisher.class);

    private final LiveAvailabilityWebSocketHandler handler;
    private final ReportService reportService;
    private final ParkingAreaService areaService;

    public LiveAvailabilityPublisher(LiveAvailabilityWebSocketHandler handler,
                                     @Lazy ReportService reportService,
                                     @Lazy ParkingAreaService areaService) {
        this.handler = handler;
        this.reportService = reportService;
        this.areaService = areaService;
    }

    public void publishSlotStatusChanged(UUID facilityId, UUID slotId, String slotNumber,
                                         UUID areaId, String status, String blockedReason) {
        Map<String, Object> payload = Map.of(
                "slotId", slotId,
                "slotNumber", slotNumber != null ? slotNumber : "",
                "areaId", areaId,
                "status", status,
                "blockedReason", blockedReason != null ? blockedReason : ""
        );
        handler.broadcast(LiveEvent.of("SLOT_UPDATED", facilityId, payload));
        log.debug("Broadcasted SLOT_UPDATED for slot {} in facility {}", slotNumber, facilityId);
    }

    public void publishVehicleEntry(UUID facilityId, UUID sessionId, String ticketNumber,
                                    String licensePlate, UUID areaId, UUID slotId) {
        Map<String, Object> payload = Map.of(
                "sessionId", sessionId,
                "ticketNumber", ticketNumber != null ? ticketNumber : "",
                "licensePlate", licensePlate != null ? licensePlate : "",
                "areaId", areaId,
                "slotId", slotId != null ? slotId.toString() : ""
        );
        handler.broadcast(LiveEvent.of("VEHICLE_ENTERED", facilityId, payload));
        log.debug("Broadcasted VEHICLE_ENTERED for vehicle {} in facility {}", licensePlate, facilityId);
    }

    public void publishVehicleExit(UUID facilityId, UUID sessionId, String licensePlate,
                                   UUID areaId, UUID slotId) {
        Map<String, Object> payload = Map.of(
                "sessionId", sessionId,
                "licensePlate", licensePlate != null ? licensePlate : "",
                "areaId", areaId,
                "slotId", slotId != null ? slotId.toString() : ""
        );
        handler.broadcast(LiveEvent.of("VEHICLE_EXITED", facilityId, payload));
        log.debug("Broadcasted VEHICLE_EXITED for vehicle {} in facility {}", licensePlate, facilityId);
    }

    public void publishHoldExpired(UUID facilityId, UUID slotId, UUID areaId) {
        Map<String, Object> payload = Map.of(
                "areaId", areaId,
                "slotId", slotId != null ? slotId.toString() : ""
        );
        handler.broadcast(LiveEvent.of("HOLD_EXPIRED", facilityId, payload));
        log.debug("Broadcasted HOLD_EXPIRED in facility {}", facilityId);
    }

    public void publishAlert(UUID facilityId, SecurityAlertResponse alert) {
        handler.broadcast(LiveEvent.of("UNAUTHORIZED_EXIT_ALERT", facilityId, alert));
        log.warn("Broadcasted UNAUTHORIZED_EXIT_ALERT for vehicle {} in facility {}", alert.licensePlate(), facilityId);
    }

    public void publishDetection(UUID facilityId, DetectionEventResponse detection) {
        handler.broadcast(LiveEvent.of("CAMERA_DETECTION", facilityId, detection));
        log.debug("Broadcasted CAMERA_DETECTION for sensor {} in facility {}", detection.sensorId(), facilityId);
    }

    public void publishAvailabilitySnapshot(UUID facilityId) {
        if (facilityId == null) return;
        try {
            FacilitySummaryResponse summary = reportService.summary(facilityId);
            List<ParkingAreaResponse> areas = areaService.list(facilityId);
            LiveAvailabilityResponse response = new LiveAvailabilityResponse(summary, areas, Instant.now());
            handler.broadcast(LiveEvent.of("AVAILABILITY_CHANGED", facilityId, response));
            log.debug("Broadcasted AVAILABILITY_CHANGED for facility {}", facilityId);
        } catch (Exception ex) {
            log.warn("Could not publish availability snapshot for facility {}: {}", facilityId, ex.getMessage());
        }
    }
}
