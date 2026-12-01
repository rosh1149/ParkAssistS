package com.parkassist.auth.service;

import com.parkassist.auth.dto.CreateInvitationRequest;
import com.parkassist.auth.dto.InvitationResponse;
import com.parkassist.auth.entity.Invitation;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.InvitationRepository;
import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.ForbiddenException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.platform.entity.AuditOutcome;
import com.parkassist.platform.entity.PlatformAuditAction;
import com.parkassist.platform.entity.PlatformSettings;
import com.parkassist.platform.repository.PlatformSettingsRepository;
import com.parkassist.platform.service.PlatformAuditService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Invitation codes for registering additional facilities. Codes are random, validated only on the server under a
 * row lock (so concurrent registrations cannot exceed the usage limit), and never written to logs or audit details.
 */
@Service
public class InvitationService {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final InvitationRepository invitationRepository;
    private final FacilityRepository facilityRepository;
    private final PlatformSettingsRepository settingsRepository;
    private final PlatformAuditService auditService;
    private final SecureRandom secureRandom = new SecureRandom();

    public InvitationService(InvitationRepository invitationRepository, FacilityRepository facilityRepository,
                             PlatformSettingsRepository settingsRepository, PlatformAuditService auditService) {
        this.invitationRepository = invitationRepository;
        this.facilityRepository = facilityRepository;
        this.settingsRepository = settingsRepository;
        this.auditService = auditService;
    }

    /** Internal helper: single-use invitation with the given expiry (no audit actor). */
    @Transactional
    public InvitationResponse createInvitation(CreateInvitationRequest request, String createdBy) {
        return create(request, createdBy, null);
    }

    @Transactional
    public InvitationResponse create(CreateInvitationRequest request, String createdBy, User actor) {
        PlatformSettings settings = settingsRepository.findById(PlatformSettings.SINGLETON_ID).orElse(null);
        int hours = request.expiresInHours() != null ? request.expiresInHours()
                : settings != null ? settings.getDefaultInvitationExpiryHours() : 72;
        int maxUses = request.maxUses() == null ? 1 : request.maxUses();
        if (actor != null && settings != null && maxUses > settings.getMaxInvitationUses()) {
            throw new BusinessRuleException("INVALID_INVITATION", "An invitation may be used at most " + settings.getMaxInvitationUses() + " times.");
        }
        UserRole role = request.role() == null ? UserRole.ADMIN : request.role();
        if (role != UserRole.ADMIN) throw new BusinessRuleException("INVALID_INVITATION", "Invitations can only register facility administrators.");
        Facility facility = request.facilityId() == null ? null : facilityRepository.findById(request.facilityId())
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        Invitation invitation = new Invitation(generateCode(), facility, role, createdBy, Instant.now().plus(Duration.ofHours(hours)));
        invitation.configure(maxUses, request.requiresApproval() == null || request.requiresApproval(),
                clean(request.intendedFor()), actor);
        Invitation saved = invitationRepository.saveAndFlush(invitation);
        if (actor != null) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("intendedFor", saved.getIntendedFor());
            details.put("maxUses", saved.getMaxUses());
            details.put("expiresAt", saved.getExpiresAt());
            details.put("requiresApproval", saved.isRequiresApproval());
            auditService.record(PlatformAuditService.Actor.of(actor), PlatformAuditAction.INVITATION_CREATED, "INVITATION",
                    saved.getId(), facility, AuditOutcome.SUCCESS, details);
        }
        return response(saved);
    }

    @Transactional(readOnly = true)
    public Page<InvitationResponse> list(int page, int size) {
        return invitationRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 200))))
                .map(InvitationService::response);
    }

    @Transactional
    public InvitationResponse revoke(UUID invitationId, User actor) {
        Invitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found"));
        if (!invitation.isActive()) throw new ConflictException("This invitation is already revoked.");
        invitation.revoke(actor.getUsername());
        auditService.record(PlatformAuditService.Actor.of(actor), PlatformAuditAction.INVITATION_REVOKED, "INVITATION",
                invitation.getId(), invitation.getFacility(), AuditOutcome.SUCCESS, Map.of("intendedFor", String.valueOf(invitation.getIntendedFor())));
        return response(invitation);
    }

    /**
     * Locks and validates a code for a registration in the caller's transaction. The caller consumes it with
     * {@link Invitation#markUsed(String)} once the registration is accepted.
     */
    @Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ForbiddenException.class)
    public Invitation lockForRegistration(String code, String username) {
        String clean = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        Invitation invitation = clean.isEmpty() ? null : invitationRepository.findByCodeForUpdate(clean).orElse(null);
        String problem = invitation == null ? "not found"
                : !invitation.isActive() ? "revoked"
                : invitation.isExpired() ? "expired"
                : invitation.isUsed() ? "usage limit reached"
                : null;
        if (problem != null) {
            auditService.recordIndependently(PlatformAuditService.Actor.anonymous(username), PlatformAuditAction.INVITATION_USE_DENIED,
                    "INVITATION", invitation == null ? null : invitation.getId(), null, AuditOutcome.DENIED, Map.of("reason", problem));
            throw new ForbiddenException("INVITATION_INVALID", switch (problem) {
                case "revoked" -> "This invitation code has been revoked.";
                case "expired" -> "This invitation code has expired. Ask the platform administrator for a new one.";
                case "usage limit reached" -> "This invitation code has already been used.";
                default -> "The invitation code is not valid.";
            });
        }
        return invitation;
    }

    public static String status(Invitation invitation) {
        if (!invitation.isActive()) return "REVOKED";
        if (invitation.isExpired()) return "EXPIRED";
        if (invitation.isUsed()) return "EXHAUSTED";
        return "ACTIVE";
    }

    public static InvitationResponse response(Invitation invitation) {
        return new InvitationResponse(invitation.getId(), invitation.getCode(),
                invitation.getFacility() != null ? invitation.getFacility().getId() : null, invitation.getRole(),
                invitation.getExpiresAt(), invitation.getCreatedBy(), invitation.getCreatedAt(), invitation.getMaxUses(),
                invitation.getUseCount(), invitation.isRequiresApproval(), invitation.getIntendedFor(), status(invitation),
                invitation.getUsedAt(), invitation.getUsedBy(), invitation.getRevokedAt(), invitation.getRevokedBy());
    }

    private String generateCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder("INV-");
            for (int i = 0; i < 12; i++) {
                if (i == 4 || i == 8) sb.append('-');
                sb.append(ALPHABET.charAt(secureRandom.nextInt(ALPHABET.length())));
            }
            code = sb.toString();
        } while (invitationRepository.findByCode(code).isPresent());
        return code;
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
