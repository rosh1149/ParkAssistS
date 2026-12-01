package com.parkassist.platform.service;

import com.parkassist.auth.entity.User;
import com.parkassist.platform.dto.PlatformDtos.SettingsResponse;
import com.parkassist.platform.dto.PlatformDtos.UpdateSettingsRequest;
import com.parkassist.platform.entity.AuditOutcome;
import com.parkassist.platform.entity.PlatformAuditAction;
import com.parkassist.platform.entity.PlatformSettings;
import com.parkassist.platform.repository.PlatformSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class PlatformSettingsService {
    private final PlatformSettingsRepository repository;
    private final PlatformAuditService auditService;

    public PlatformSettingsService(PlatformSettingsRepository repository, PlatformAuditService auditService) {
        this.repository = repository;
        this.auditService = auditService;
    }

    @Transactional
    public SettingsResponse get() {
        return response(settings());
    }

    @Transactional
    public SettingsResponse update(UpdateSettingsRequest request, User actor) {
        PlatformSettings settings = repository.findSingletonForUpdate().orElseGet(this::settings);
        Map<String, Object> changes = new LinkedHashMap<>();
        if (settings.isInvitationRegistrationEnabled() != request.invitationRegistrationEnabled()) changes.put("invitationRegistrationEnabled", request.invitationRegistrationEnabled());
        if (settings.getDefaultInvitationExpiryHours() != request.defaultInvitationExpiryHours()) changes.put("defaultInvitationExpiryHours", request.defaultInvitationExpiryHours());
        if (settings.getMaxInvitationUses() != request.maxInvitationUses()) changes.put("maxInvitationUses", request.maxInvitationUses());
        String email = request.supportEmail() == null || request.supportEmail().isBlank() ? null : request.supportEmail().trim();
        if (!java.util.Objects.equals(settings.getSupportEmail(), email)) changes.put("supportEmail", email == null ? "-" : email);
        settings.update(request.invitationRegistrationEnabled(), request.defaultInvitationExpiryHours(), request.maxInvitationUses(), email, actor.getId());
        repository.saveAndFlush(settings);
        if (!changes.isEmpty()) {
            auditService.record(PlatformAuditService.Actor.of(actor), PlatformAuditAction.PLATFORM_SETTINGS_UPDATED, "SETTINGS", "1",
                    null, AuditOutcome.SUCCESS, changes);
        }
        return response(settings);
    }

    private PlatformSettings settings() {
        return repository.findById(PlatformSettings.SINGLETON_ID)
                .orElseGet(() -> repository.saveAndFlush(new PlatformSettings(PlatformSettings.SINGLETON_ID)));
    }

    private static SettingsResponse response(PlatformSettings s) {
        return new SettingsResponse(s.isInvitationRegistrationEnabled(), s.getDefaultInvitationExpiryHours(), s.getMaxInvitationUses(),
                s.getSupportEmail(), s.getSuperAdminBootstrappedAt(), s.getUpdatedAt());
    }
}
