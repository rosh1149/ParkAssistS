package com.parkassist.auth;

import com.parkassist.auth.dto.CreateStaffRequest;
import com.parkassist.auth.dto.RegisterFacilityAdminRequest;
import com.parkassist.auth.entity.AdminBootstrapState;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.AdminBootstrapStateRepository;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.auth.service.AdminBootstrapOperationLock;
import com.parkassist.auth.service.InvitationService;
import com.parkassist.auth.service.OnboardingService;
import com.parkassist.auth.service.StaffService;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.FacilityType;
import com.parkassist.facility.repository.FacilityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserMfaRegistrationTests {

    @Mock
    private FacilityRepository facilityRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AdminBootstrapStateRepository bootstrapStateRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private InvitationService invitationService;

    private Facility facility;

    @BeforeEach
    void setUp() {
        facility = new Facility("Test Facility", FacilityType.PRIVATE, "123 Main Street", 120);
        when(passwordEncoder.encode("TestPassword123")).thenReturn("encoded-password");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void adminOnboardingCreatesUserWithMfaDisabled() {
        when(facilityRepository.save(any(Facility.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(bootstrapStateRepository.findSingletonForUpdate())
                .thenReturn(Optional.of(new AdminBootstrapState(AdminBootstrapState.SINGLETON_ID, null)));

        OnboardingService service = new OnboardingService(
                facilityRepository,
                passwordEncoder,
                invitationService,
                bootstrapStateRepository,
                new AdminBootstrapOperationLock(),
                new com.parkassist.facility.service.FacilityProvisioningService(facilityRepository, userRepository,
                        org.mockito.Mockito.mock(com.parkassist.platform.repository.FacilityAdminAssignmentRepository.class),
                        org.mockito.Mockito.mock(com.parkassist.platform.repository.FacilityRegistrationRequestRepository.class)),
                org.mockito.Mockito.mock(com.parkassist.platform.repository.FacilityRegistrationRequestRepository.class),
                org.mockito.Mockito.mock(com.parkassist.platform.repository.PlatformSettingsRepository.class),
                org.mockito.Mockito.mock(com.parkassist.platform.service.PlatformAuditService.class));
        RegisterFacilityAdminRequest request = new RegisterFacilityAdminRequest(
                "Test Facility", FacilityType.PRIVATE, "123 Main Street", 120,
                "Test Owner", "test-admin", "TestPassword123", "TestPassword123", null);

        service.registerFacilityAndAdmin(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        assertFalse(userCaptor.getValue().isMfaEnabled());
    }

    @Test
    void staffCreationCreatesUserWithMfaDisabled() {
        UUID facilityId = UUID.randomUUID();
        when(facilityRepository.findById(facilityId)).thenReturn(Optional.of(facility));

        StaffService service = new StaffService(userRepository, facilityRepository, passwordEncoder);
        service.create(facilityId, new CreateStaffRequest(
                "Entry Operator", "test-entry", "TestPassword123", UserRole.STAFF_ENTRY, "Gate A"));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        assertFalse(userCaptor.getValue().isMfaEnabled());
    }
}
