package com.parkassist.auth.service;

import com.parkassist.auth.dto.RegisterFacilityAdminRequest;
import com.parkassist.auth.dto.RegisterFacilityAdminResponse;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.entity.AdminBootstrapState;
import com.parkassist.auth.repository.AdminBootstrapStateRepository;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.DuplicateUsernameException;
import com.parkassist.common.exception.ForbiddenException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OnboardingService {

    private static final int DEFAULT_HOLD_TIMEOUT_SECONDS = 120;

    private final FacilityRepository facilityRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final InvitationService invitationService;
    private final AdminBootstrapStateRepository bootstrapStateRepository;
    private final AdminBootstrapOperationLock bootstrapOperationLock;

    public OnboardingService(
            FacilityRepository facilityRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            InvitationService invitationService,
            AdminBootstrapStateRepository bootstrapStateRepository,
            AdminBootstrapOperationLock bootstrapOperationLock
    ) {
        this.facilityRepository = facilityRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.invitationService = invitationService;
        this.bootstrapStateRepository = bootstrapStateRepository;
        this.bootstrapOperationLock = bootstrapOperationLock;
    }

    public boolean isInitialSetupRequired() {
        return facilityRepository.count() == 0
                && !bootstrapStateRepository.findById(AdminBootstrapState.SINGLETON_ID)
                .orElseThrow(() -> new IllegalStateException("Admin bootstrap state has not been initialized"))
                .isCompleted();
    }

    public long getFacilityCount() {
        return facilityRepository.count();
    }

    @Transactional
    public RegisterFacilityAdminResponse registerFacilityAndAdmin(
            RegisterFacilityAdminRequest request
    ) {
        return bootstrapOperationLock.execute(() -> registerFacilityAndAdminLocked(request));
    }

    private RegisterFacilityAdminResponse registerFacilityAndAdminLocked(
            RegisterFacilityAdminRequest request
    ) {
        AdminBootstrapState bootstrapState = bootstrapStateRepository.findSingletonForUpdate()
                .orElseThrow(() -> new IllegalStateException("Admin bootstrap state has not been initialized"));
        boolean isFirstSetup = facilityRepository.count() == 0;
        if (isFirstSetup && bootstrapState.isCompleted()) {
            throw new ForbiddenException("Initial administrator setup has already been completed.");
        }
        if (!isFirstSetup) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            boolean isAdmin = auth != null && auth.isAuthenticated() && auth.getAuthorities().stream()
                    .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

            boolean hasValidInvite = request.invitationCode() != null
                    && invitationService.validateAndConsume(request.invitationCode());

            if (!isAdmin && !hasValidInvite) {
                throw new ForbiddenException(
                        "Public onboarding is only available for initial setup. Registering additional facilities requires administrator authorization or a valid invitation code."
                );
            }
        }

        if (userRepository.existsByUsername(request.username())) {
            throw new DuplicateUsernameException("Username is already registered");
        }

        int holdTimeout = request.holdTimeoutSeconds() != null
                ? request.holdTimeoutSeconds()
                : DEFAULT_HOLD_TIMEOUT_SECONDS;

        Facility facility = new Facility(
                request.facilityName(),
                request.facilityType(),
                request.address(),
                holdTimeout
        );

        Facility savedFacility = facilityRepository.save(facility);

        String encodedPassword = passwordEncoder.encode(request.password());

        User admin = new User(
                savedFacility,
                request.username(),
                encodedPassword,
                UserRole.ADMIN,
                request.adminName(),
                null
        );
        admin.setMfaEnabled(false);

        User savedAdmin;
        try {
            savedAdmin = userRepository.saveAndFlush(admin);
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateUsernameException("Username is already registered");
        }
        bootstrapState.markCompleted();

        return new RegisterFacilityAdminResponse(
                savedFacility.getId(),
                savedAdmin.getId(),
                savedFacility.getName(),
                savedAdmin.getUsername()
        );
    }
}
