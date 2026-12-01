package com.parkassist.platform.service;

import com.parkassist.auth.entity.User;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.dto.FacilityDetails;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.RegistrationSource;
import com.parkassist.facility.service.FacilityProvisioningService;
import com.parkassist.platform.dto.PlatformDtos.PageResponse;
import com.parkassist.platform.dto.PlatformDtos.RegistrationResponse;
import com.parkassist.platform.entity.AuditOutcome;
import com.parkassist.platform.entity.FacilityRegistrationRequest;
import com.parkassist.platform.entity.PlatformAuditAction;
import com.parkassist.platform.entity.RegistrationStatus;
import com.parkassist.platform.repository.FacilityRegistrationRequestRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Super Admin review of pending registrations. Approval creates the facility and its administrator account (with
 * the password the applicant chose, stored only as a hash) and assigns them. Rejection records the reason. Both
 * clear the stored password hash and are audited.
 */
@Service
public class RegistrationReviewService {
    private final FacilityRegistrationRequestRepository requestRepository;
    private final FacilityProvisioningService provisioningService;
    private final PlatformAuditService auditService;

    public RegistrationReviewService(FacilityRegistrationRequestRepository requestRepository,
                                     FacilityProvisioningService provisioningService, PlatformAuditService auditService) {
        this.requestRepository = requestRepository;
        this.provisioningService = provisioningService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<RegistrationResponse> list(RegistrationStatus status, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)));
        Page<FacilityRegistrationRequest> result = status == null
                ? requestRepository.findAllByOrderBySubmittedAtDesc(pageable)
                : requestRepository.findAllByStatusOrderBySubmittedAtDesc(status, pageable);
        return new PageResponse<>(result.map(RegistrationReviewService::response).getContent(), result.getTotalElements(),
                result.getNumber(), result.getSize());
    }

    @Transactional(readOnly = true)
    public RegistrationResponse get(UUID id) {
        return response(requestRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Registration not found")));
    }

    @Transactional
    public RegistrationResponse approve(UUID id, String note, User reviewer) {
        FacilityRegistrationRequest request = pending(id);
        if (request.getAdminPasswordHash() == null) {
            throw new ConflictException("This registration has no administrator credentials; reject it and register the facility directly.");
        }
        provisioningService.assertUsernameAvailable(request.getAdminUsername(), false);
        provisioningService.assertNotDuplicate(request.getFacilityName(), request.getCity(), null, request.getId());
        FacilityDetails details = new FacilityDetails(request.getFacilityName(), request.getFacilityType(), request.getAddress(),
                request.getHoldTimeoutSeconds(), request.getCity(), request.getState(), request.getPostalCode(), request.getContactPhone(),
                request.getContactEmail(), request.getDeclaredCapacity(), request.getFloorCount(), request.getOperatingHours(),
                request.getDescription());
        RegistrationSource source = request.getSource() == RegistrationSource.INVITATION ? RegistrationSource.INVITATION : RegistrationSource.SUPER_ADMIN;
        Facility facility = provisioningService.createFacility(details, source);
        User admin = provisioningService.createFacilityAdmin(facility, request.getAdminName(), request.getAdminUsername(),
                request.getAdminPasswordHash(), reviewer);
        request.approve(reviewer, clean(note), facility, admin);
        Map<String, Object> audit = new LinkedHashMap<>();
        audit.put("facilityName", facility.getName());
        audit.put("facilityRef", facility.getCode());
        audit.put("adminUsername", admin.getUsername());
        audit.put("note", clean(note));
        auditService.record(PlatformAuditService.Actor.of(reviewer), PlatformAuditAction.REGISTRATION_APPROVED, "REGISTRATION",
                request.getId(), facility, AuditOutcome.SUCCESS, audit);
        return response(request);
    }

    @Transactional
    public RegistrationResponse reject(UUID id, String reason, User reviewer) {
        FacilityRegistrationRequest request = pending(id);
        request.reject(reviewer, reason.trim());
        auditService.record(PlatformAuditService.Actor.of(reviewer), PlatformAuditAction.REGISTRATION_REJECTED, "REGISTRATION",
                request.getId(), null, AuditOutcome.SUCCESS,
                Map.of("facilityName", request.getFacilityName(), "adminUsername", request.getAdminUsername(), "reason", reason.trim()));
        return response(request);
    }

    private FacilityRegistrationRequest pending(UUID id) {
        FacilityRegistrationRequest request = requestRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Registration not found"));
        if (request.getStatus() != RegistrationStatus.PENDING) {
            throw new ConflictException("This registration was already " + request.getStatus().name().toLowerCase() + ".");
        }
        return request;
    }

    public static RegistrationResponse response(FacilityRegistrationRequest r) {
        return new RegistrationResponse(r.getId(), r.getStatus(), r.getSource(), r.getFacilityName(), r.getFacilityType(), r.getAddress(),
                r.getCity(), r.getState(), r.getPostalCode(), r.getContactPhone(), r.getContactEmail(), r.getDeclaredCapacity(),
                r.getFloorCount(), r.getOperatingHours(), r.getDescription(), r.getHoldTimeoutSeconds(), r.getAdminName(),
                r.getAdminUsername(), r.getSubmittedAt(), r.getInvitation() == null ? null : r.getInvitation().getIntendedFor(),
                r.getReviewedAt(), r.getReviewedBy() == null ? null : r.getReviewedBy().getName(), r.getReviewNote(),
                r.getFacility() == null ? null : r.getFacility().getId(), r.getFacility() == null ? null : r.getFacility().getCode());
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
