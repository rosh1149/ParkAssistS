package com.parkassist.auth.service;

import com.parkassist.auth.dto.RegisterFacilityAdminRequest;
import com.parkassist.auth.dto.RegisterFacilityAdminResponse;
import com.parkassist.auth.entity.AdminBootstrapState;
import com.parkassist.auth.entity.Invitation;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.AdminBootstrapStateRepository;
import com.parkassist.common.exception.ForbiddenException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.RegistrationSource;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.facility.service.FacilityProvisioningService;
import com.parkassist.platform.entity.AuditOutcome;
import com.parkassist.platform.entity.FacilityRegistrationRequest;
import com.parkassist.platform.entity.PlatformAuditAction;
import com.parkassist.platform.entity.PlatformSettings;
import com.parkassist.platform.repository.FacilityRegistrationRequestRepository;
import com.parkassist.platform.repository.PlatformSettingsRepository;
import com.parkassist.platform.service.PlatformAuditService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Public facility registration.
 *
 * <ol>
 *   <li><b>Initial setup</b>: while no facility exists and setup has never completed, the first facility and its
 *       administrator are created directly. This can happen only once.</li>
 *   <li><b>Invitation</b>: afterwards, registration requires a valid invitation code issued by a Super Admin.
 *       By default this only creates a PENDING request; nothing is created and no access is granted until a
 *       Super Admin approves it. Pre-approved invitations activate the facility immediately.</li>
 * </ol>
 * Facility administrators cannot register further facilities; Super Admins do that through the platform API.
 */
@Service
public class OnboardingService {
    private final FacilityRepository facilityRepository;
    private final PasswordEncoder passwordEncoder;
    private final InvitationService invitationService;
    private final AdminBootstrapStateRepository bootstrapStateRepository;
    private final AdminBootstrapOperationLock bootstrapOperationLock;
    private final FacilityProvisioningService provisioningService;
    private final FacilityRegistrationRequestRepository requestRepository;
    private final PlatformSettingsRepository settingsRepository;
    private final PlatformAuditService auditService;

    public OnboardingService(FacilityRepository facilityRepository, PasswordEncoder passwordEncoder,
                             InvitationService invitationService, AdminBootstrapStateRepository bootstrapStateRepository,
                             AdminBootstrapOperationLock bootstrapOperationLock, FacilityProvisioningService provisioningService,
                             FacilityRegistrationRequestRepository requestRepository, PlatformSettingsRepository settingsRepository,
                             PlatformAuditService auditService) {
        this.facilityRepository = facilityRepository;
        this.passwordEncoder = passwordEncoder;
        this.invitationService = invitationService;
        this.bootstrapStateRepository = bootstrapStateRepository;
        this.bootstrapOperationLock = bootstrapOperationLock;
        this.provisioningService = provisioningService;
        this.requestRepository = requestRepository;
        this.settingsRepository = settingsRepository;
        this.auditService = auditService;
    }

    public boolean isInitialSetupRequired() {
        return facilityRepository.count() == 0
                && !provisioningService.platformAdministratorExists()
                && !bootstrapStateRepository.findById(AdminBootstrapState.SINGLETON_ID)
                .orElseThrow(() -> new IllegalStateException("Admin bootstrap state has not been initialized"))
                .isCompleted();
    }

    public long getFacilityCount() {
        return facilityRepository.count();
    }

    @Transactional
    public RegisterFacilityAdminResponse registerFacilityAndAdmin(RegisterFacilityAdminRequest request) {
        return bootstrapOperationLock.execute(() -> registerLocked(request));
    }

    private RegisterFacilityAdminResponse registerLocked(RegisterFacilityAdminRequest request) {
        AdminBootstrapState bootstrapState = bootstrapStateRepository.findSingletonForUpdate()
                .orElseThrow(() -> new IllegalStateException("Admin bootstrap state has not been initialized"));
        boolean noFacilities = facilityRepository.count() == 0;
        if (noFacilities && bootstrapState.isCompleted()) {
            throw new ForbiddenException("Initial administrator setup has already been completed.");
        }
        if (noFacilities && !provisioningService.platformAdministratorExists()) {
            return initialSetup(request, bootstrapState);
        }
        if (request.invitationCode() == null || request.invitationCode().isBlank()) {
            throw new ForbiddenException(
                    "Public onboarding is only available for initial setup. Registering additional facilities requires a valid invitation code from the platform administrator.");
        }
        PlatformSettings settings = settingsRepository.findById(PlatformSettings.SINGLETON_ID).orElse(null);
        if (settings != null && !settings.isInvitationRegistrationEnabled()) {
            throw new ForbiddenException("REGISTRATION_CLOSED", "Registration with invitation codes is currently closed.");
        }
        Invitation invitation = invitationService.lockForRegistration(request.invitationCode(), request.username());
        provisioningService.assertUsernameAvailable(request.username(), true);
        provisioningService.assertNotDuplicate(request.facilityName(), request.city(), null, null);
        invitation.markUsed(request.username().trim());

        FacilityRegistrationRequest registration = newRequest(request, RegistrationSource.INVITATION);
        registration.attachInvitation(invitation);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("facilityName", request.facilityName());
        details.put("city", request.city());
        details.put("adminUsername", request.username());
        details.put("intendedFor", invitation.getIntendedFor());

        if (invitation.isRequiresApproval()) {
            registration = requestRepository.saveAndFlush(registration);
            auditService.record(PlatformAuditService.Actor.anonymous(request.username()), PlatformAuditAction.REGISTRATION_SUBMITTED,
                    "REGISTRATION", registration.getId(), null, AuditOutcome.SUCCESS, details);
            return new RegisterFacilityAdminResponse(null, null, request.facilityName(), request.username(), "PENDING_APPROVAL",
                    registration.getId(), "Registration submitted. You can sign in once the platform administrator approves it.");
        }

        Facility facility = provisioningService.createFacility(request.facilityDetails(), RegistrationSource.INVITATION);
        User admin = provisioningService.createFacilityAdmin(facility, request.adminName(), request.username(),
                registration.getAdminPasswordHash(), null);
        registration.approve(null, "Pre-approved invitation", facility, admin);
        requestRepository.saveAndFlush(registration);
        auditService.record(PlatformAuditService.Actor.anonymous(request.username()), PlatformAuditAction.FACILITY_REGISTERED,
                "FACILITY", facility.getId(), facility, AuditOutcome.SUCCESS, details);
        return new RegisterFacilityAdminResponse(facility.getId(), admin.getId(), facility.getName(), admin.getUsername());
    }

    private RegisterFacilityAdminResponse initialSetup(RegisterFacilityAdminRequest request, AdminBootstrapState bootstrapState) {
        provisioningService.assertUsernameAvailable(request.username(), false);
        Facility facility = provisioningService.createFacility(request.facilityDetails(), RegistrationSource.INITIAL_SETUP);
        User admin = provisioningService.createFacilityAdmin(facility, request.adminName(), request.username(),
                passwordEncoder.encode(request.password()), null);
        bootstrapState.markCompleted();
        auditService.record(PlatformAuditService.Actor.anonymous(request.username()), PlatformAuditAction.FACILITY_REGISTERED,
                "FACILITY", facility.getId(), facility, AuditOutcome.SUCCESS, Map.of("source", "initial setup"));
        return new RegisterFacilityAdminResponse(facility.getId(), admin.getId(), facility.getName(), admin.getUsername());
    }

    private FacilityRegistrationRequest newRequest(RegisterFacilityAdminRequest request, RegistrationSource source) {
        FacilityRegistrationRequest registration = new FacilityRegistrationRequest(source, request.facilityName().trim(),
                request.facilityType(), request.address().trim(), request.holdTimeoutSeconds(), request.adminName().trim(),
                request.username().trim(), passwordEncoder.encode(request.password()));
        registration.details(blank(request.city()), blank(request.state()), blank(request.postalCode()), blank(request.contactPhone()),
                blank(request.contactEmail()), request.totalCapacity(), request.floors(), blank(request.operatingHours()),
                blank(request.description()));
        return registration;
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
