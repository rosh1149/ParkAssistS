package com.parkassist.reporting.service;

import com.parkassist.audit.dto.AuditLogResponse;
import com.parkassist.audit.entity.AuditLog;
import com.parkassist.audit.repository.AuditLogRepository;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.parking.entity.ParkingAreaType;
import com.parkassist.parking.entity.ParkingSession;
import com.parkassist.parking.entity.ParkingSlotStatus;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingSessionRepository;
import com.parkassist.parking.repository.ParkingSlotRepository;
import com.parkassist.payment.entity.PaymentStatus;
import com.parkassist.payment.repository.PaymentRepository;
import com.parkassist.reporting.dto.FacilitySummaryResponse;
import com.parkassist.reporting.dto.ParkingHistoryResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Service
public class ReportService {

    private final FacilityRepository facilityRepository;
    private final ParkingAreaRepository areaRepository;
    private final ParkingSlotRepository slotRepository;
    private final ParkingSessionRepository sessionRepository;
    private final PaymentRepository paymentRepository;
    private final AuditLogRepository auditLogRepository;

    public ReportService(FacilityRepository facilityRepository, ParkingAreaRepository areaRepository,
                         ParkingSlotRepository slotRepository, ParkingSessionRepository sessionRepository,
                         PaymentRepository paymentRepository, AuditLogRepository auditLogRepository) {
        this.facilityRepository = facilityRepository;
        this.areaRepository = areaRepository;
        this.slotRepository = slotRepository;
        this.sessionRepository = sessionRepository;
        this.paymentRepository = paymentRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(readOnly = true)
    public FacilitySummaryResponse summary(UUID facilityId) {
        if (!facilityRepository.existsById(facilityId)) throw new ResourceNotFoundException("Facility not found");
        int capacity = 0;
        int occupied = 0;
        int available = 0;
        int held = 0;
        int blocked = 0;
        for (var area : areaRepository.findAllByFacilityId(facilityId)) {
            if (area.getAreaType() == ParkingAreaType.CAPACITY_BASED) {
                capacity += area.getMaxCapacity();
                occupied += area.getCurrentOccupancy();
                if (area.getStatus() == com.parkassist.parking.entity.ParkingAreaStatus.BLOCKED) {
                    blocked += area.getMaxCapacity() - area.getCurrentOccupancy();
                } else {
                    available += area.getMaxCapacity() - area.getCurrentOccupancy();
                }
            } else {
                var slots = slotRepository.findAllByAreaFacilityIdAndAreaId(facilityId, area.getId());
                capacity += slots.size();
                for (var slot : slots) {
                    if (area.getStatus() == com.parkassist.parking.entity.ParkingAreaStatus.BLOCKED
                            && slot.getStatus() == ParkingSlotStatus.AVAILABLE) {
                        blocked++;
                        continue;
                    }
                    switch (slot.getStatus()) {
                        case AVAILABLE -> available++;
                        case HELD -> held++;
                        case OCCUPIED -> occupied++;
                        case BLOCKED -> blocked++;
                    }
                }
            }
        }
        Instant start = LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant end = start.plusSeconds(86_400);
        List<ParkingSession> sessions = sessionRepository.findOverlapping(facilityId, start, end);
        long entries = sessions.stream().filter(session -> inRange(session.getEntryTime(), start, end)).count();
        long exits = sessions.stream().filter(session -> session.getExitTime() != null && inRange(session.getExitTime(), start, end)).count();
        BigDecimal revenue = BigDecimal.ZERO;
        for (var payment : paymentRepository.findAllByFacilityIdAndPaymentTimeBetween(facilityId, start, end)) {
            if (payment.getPaymentStatus() == PaymentStatus.COMPLETED) revenue = revenue.add(payment.getAmount());
            else if (payment.getPaymentStatus() == PaymentStatus.REFUNDED) revenue = revenue.subtract(payment.getAmount());
        }
        double utilization = capacity > 0
                ? Math.round(((double) occupied / capacity) * 1000.0) / 10.0
                : 0.0;
        return new FacilitySummaryResponse(capacity, occupied, available, held, blocked, entries, exits, revenue, utilization);
    }

    @Transactional(readOnly = true)
    public List<ParkingHistoryResponse> history(UUID facilityId) {
        return sessionRepository.findAllByFacilityId(facilityId).stream().map(this::historyItem).toList();
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> staffActivity(UUID facilityId) {
        return auditLogRepository.findAllByFacilityIdOrderByCreatedAtDesc(facilityId).stream().map(this::auditItem).toList();
    }

    private boolean inRange(Instant value, Instant start, Instant end) {
        return value != null && !value.isBefore(start) && value.isBefore(end);
    }

    private ParkingHistoryResponse historyItem(ParkingSession session) {
        return new ParkingHistoryResponse(session.getId(), session.getTicket().getTicketNumber(),
                session.getVehicle().getLicensePlate(), session.getArea().getName(),
                session.getSlot() == null ? null : session.getSlot().getSlotNumber(),
                session.getEntryTime(), session.getExitTime(), session.getStatus());
    }

    private AuditLogResponse auditItem(AuditLog log) {
        return new AuditLogResponse(log.getId(),
                log.getActorUser() == null ? null : log.getActorUser().getId(),
                log.getActorUser() == null ? "System" : log.getActorUser().getName(),
                log.getActionType(), log.getCreatedAt(), log.getNotes(),
                log.getOriginalSlot() == null ? null : log.getOriginalSlot().getId(),
                log.getSelectedSlot() == null ? null : log.getSelectedSlot().getId());
    }
}
