package com.parkassist.auth.service;

import com.parkassist.auth.dto.CreateInvitationRequest;
import com.parkassist.auth.dto.InvitationResponse;
import com.parkassist.auth.entity.Invitation;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.InvitationRepository;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

@Service
public class InvitationService {

    private final InvitationRepository invitationRepository;
    private final FacilityRepository facilityRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public InvitationService(
            InvitationRepository invitationRepository,
            FacilityRepository facilityRepository
    ) {
        this.invitationRepository = invitationRepository;
        this.facilityRepository = facilityRepository;
    }

    @Transactional
    public InvitationResponse createInvitation(CreateInvitationRequest request, String createdBy) {
        Facility facility = null;
        if (request.facilityId() != null) {
            facility = facilityRepository.findById(request.facilityId()).orElse(null);
        }

        int hours = request.expiresInHours() != null ? request.expiresInHours() : 72;
        String code = generateCode();

        Invitation invitation = new Invitation(
                code,
                facility,
                request.role() != null ? request.role() : UserRole.ADMIN,
                createdBy,
                Instant.now().plus(Duration.ofHours(hours))
        );
        Invitation saved = invitationRepository.saveAndFlush(invitation);

        return new InvitationResponse(
                saved.getId(),
                saved.getCode(),
                saved.getFacility() != null ? saved.getFacility().getId() : null,
                saved.getRole(),
                saved.getExpiresAt(),
                saved.getCreatedBy()
        );
    }

    @Transactional
    public boolean validateAndConsume(String code) {
        if (code == null || code.isBlank()) return false;

        return invitationRepository.findByCode(code.trim())
                .filter(inv -> !inv.isUsed())
                .filter(inv -> !inv.isExpired())
                .map(inv -> {
                    inv.markUsed("system-onboarding");
                    invitationRepository.saveAndFlush(inv);
                    return true;
                })
                .orElse(false);
    }

    private String generateCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder("INV-");
        for (int i = 0; i < 10; i++) {
            sb.append(chars.charAt(secureRandom.nextInt(chars.length())));
        }
        return sb.toString();
    }
}
