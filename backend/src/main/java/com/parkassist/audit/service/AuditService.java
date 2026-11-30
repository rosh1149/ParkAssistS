package com.parkassist.audit.service;

import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.audit.entity.AuditLog;
import com.parkassist.audit.repository.AuditLogRepository;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.parking.entity.ParkingSlot;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    public AuditService(AuditLogRepository auditLogRepository, UserRepository userRepository) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public void record(Facility facility, User actor, AuditActionType action, ParkingSlot originalSlot, ParkingSlot selectedSlot, String notes) {
        User facilityActor = userRepository.findByIdAndFacilityId(actor.getId(), facility.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Executing user not found for this facility"));
        auditLogRepository.save(new AuditLog(facility, facilityActor, action, originalSlot, selectedSlot, notes));
    }

    @Transactional
    public void recordAdminBootstrap(Facility facility) {
        auditLogRepository.save(AuditLog.adminBootstrap(facility));
    }
}
