package com.parkassist.auth.service;

import com.parkassist.audit.service.AuditService;
import com.parkassist.auth.dto.AdminRecoveryRequest;
import com.parkassist.auth.dto.AdminRecoveryResponse;
import com.parkassist.auth.entity.AdminBootstrapState;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.AdminBootstrapStateRepository;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.DuplicateUsernameException;
import com.parkassist.common.exception.ForbiddenException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.repository.FacilityRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Service
public class AdminRecoveryService {

    private static final int MIN_RECOVERY_TOKEN_LENGTH = 32;

    private final AdminBootstrapStateRepository bootstrapStateRepository;
    private final FacilityRepository facilityRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final AdminBootstrapOperationLock bootstrapOperationLock;
    private final String configuredRecoveryToken;
    private com.parkassist.facility.service.FacilityProvisioningService provisioningService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setProvisioningService(com.parkassist.facility.service.FacilityProvisioningService provisioningService) {
        this.provisioningService = provisioningService;
    }

    public AdminRecoveryService(
            AdminBootstrapStateRepository bootstrapStateRepository,
            FacilityRepository facilityRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            AdminBootstrapOperationLock bootstrapOperationLock,
            @Value("${app.admin-recovery.token:}") String configuredRecoveryToken
    ) {
        if (!configuredRecoveryToken.isBlank()
                && configuredRecoveryToken.length() < MIN_RECOVERY_TOKEN_LENGTH) {
            throw new IllegalArgumentException("Administrator recovery token must be at least 32 characters.");
        }
        this.bootstrapStateRepository = bootstrapStateRepository;
        this.facilityRepository = facilityRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.bootstrapOperationLock = bootstrapOperationLock;
        this.configuredRecoveryToken = configuredRecoveryToken;
    }

    @Transactional
    public AdminRecoveryResponse recover(String providedToken, AdminRecoveryRequest request) {
        return bootstrapOperationLock.execute(() -> recoverLocked(providedToken, request));
    }

    private AdminRecoveryResponse recoverLocked(String providedToken, AdminRecoveryRequest request) {
        if (!isValidRecoveryToken(providedToken)) {
            throw new ForbiddenException("Administrator recovery is not authorized.");
        }

        AdminBootstrapState bootstrapState = bootstrapStateRepository.findSingletonForUpdate()
                .orElseThrow(() -> new IllegalStateException("Admin bootstrap state has not been initialized"));
        if (bootstrapState.isCompleted() || userRepository.existsByRole(UserRole.ADMIN)) {
            throw new ConflictException("The one-time administrator recovery has already been completed.");
        }

        var facility = facilityRepository.findById(request.facilityId())
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        if (userRepository.existsByUsername(request.username())) {
            throw new DuplicateUsernameException("Username is already registered");
        }

        User admin = new User(
                facility,
                request.username(),
                passwordEncoder.encode(request.password()),
                UserRole.ADMIN,
                request.name(),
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
        auditService.recordAdminBootstrap(facility);
        return new AdminRecoveryResponse(
                savedAdmin.getId(),
                facility.getId(),
                savedAdmin.getUsername(),
                "Administrator account created. Sign in with the password you supplied."
        );
    }

    private boolean isValidRecoveryToken(String providedToken) {
        if (configuredRecoveryToken.isBlank()
                || providedToken == null
                || providedToken.length() < MIN_RECOVERY_TOKEN_LENGTH
                || providedToken.length() > 512) {
            return false;
        }
        return MessageDigest.isEqual(
                configuredRecoveryToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8)
        );
    }
}
