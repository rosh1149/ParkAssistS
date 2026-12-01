package com.parkassist.auth;

import com.parkassist.auth.controller.AuthController;
import com.parkassist.auth.dto.RegisterFacilityAdminRequest;
import com.parkassist.auth.entity.Invitation;
import com.parkassist.auth.entity.AdminBootstrapState;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.AdminBootstrapStateRepository;
import com.parkassist.auth.repository.InvitationRepository;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.auth.service.AuthenticationService;
import com.parkassist.auth.service.AdminBootstrapOperationLock;
import com.parkassist.auth.service.InvitationService;
import com.parkassist.auth.service.MfaService;
import com.parkassist.auth.service.OnboardingService;
import com.parkassist.auth.service.PasswordResetService;
import com.parkassist.auth.service.RefreshTokenService;
import com.parkassist.auth.service.TokenRevocationService;
import com.parkassist.common.api.GlobalExceptionHandler;
import com.parkassist.common.exception.ForbiddenException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.FacilityType;
import com.parkassist.facility.repository.FacilityRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ProductionOnboardingPolicyTests {

    @Mock
    private FacilityRepository facilityRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private InvitationRepository invitationRepository;

    @Mock
    private AdminBootstrapStateRepository bootstrapStateRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private com.parkassist.platform.repository.FacilityAdminAssignmentRepository assignmentRepository;

    @Mock
    private com.parkassist.platform.repository.FacilityRegistrationRequestRepository requestRepository;

    @Mock
    private com.parkassist.platform.repository.PlatformSettingsRepository settingsRepository;

    private OnboardingService onboardingService;
    private Facility facility;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        facility = new Facility("First Facility", FacilityType.PRIVATE, "123 Main Street", 120);
        com.parkassist.platform.service.PlatformAuditService auditService = org.mockito.Mockito.mock(com.parkassist.platform.service.PlatformAuditService.class);
        InvitationService invitationService = new InvitationService(invitationRepository, facilityRepository,
                settingsRepository, auditService);
        com.parkassist.facility.service.FacilityProvisioningService provisioning = new com.parkassist.facility.service.FacilityProvisioningService(
                facilityRepository, userRepository, assignmentRepository, requestRepository);
        when(bootstrapStateRepository.findSingletonForUpdate())
                .thenReturn(Optional.of(new AdminBootstrapState(AdminBootstrapState.SINGLETON_ID, null)));
        MockEnvironment testEnvironment = new MockEnvironment();
        testEnvironment.setActiveProfiles("test");
        onboardingService = new OnboardingService(
                facilityRepository,
                passwordEncoder,
                invitationService,
                bootstrapStateRepository,
                new AdminBootstrapOperationLock(),
                provisioning,
                requestRepository,
                settingsRepository,
                auditService);
        AuthController authController = new AuthController(
                org.mockito.Mockito.mock(AuthenticationService.class),
                onboardingService,
                org.mockito.Mockito.mock(TokenRevocationService.class),
                org.mockito.Mockito.mock(RefreshTokenService.class),
                org.mockito.Mockito.mock(PasswordResetService.class),
                org.mockito.Mockito.mock(MfaService.class),
                org.mockito.Mockito.mock(com.parkassist.auth.service.AccountService.class),
                userRepository,
                false,
                testEnvironment
        );
        mockMvc = MockMvcBuilders.standaloneSetup(authController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void productionOnboardingAllowsFirstAdminWhenNoFacilityExists() throws Exception {
        when(facilityRepository.count()).thenReturn(0L, 1L);
        when(facilityRepository.save(any(Facility.class))).thenReturn(facility);
        when(userRepository.saveAndFlush(any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(passwordEncoder.encode("SecurePass123")).thenReturn("hashed-password");

        mockMvc.perform(post("/auth/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("first-admin", null)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/auth/onboarding")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestJson("duplicate-admin", null)))
                        .andExpect(status().isForbidden());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        verify(facilityRepository, times(1)).save(any(Facility.class));
        User createdAdmin = userCaptor.getValue();
        assertEquals(UserRole.ADMIN, createdAdmin.getRole());
        assertEquals("hashed-password", createdAdmin.getPasswordHash());
        assertFalse(createdAdmin.isMfaEnabled());
    }

    @Test
    void productionOnboardingRejectsSubsequentUnauthorizedAdminRegistration() throws Exception {
        when(facilityRepository.count()).thenReturn(1L);
        when(invitationRepository.findByCodeForUpdate("PARKASSIST-INVITE-2026")).thenReturn(Optional.empty());

        mockMvc.perform(post("/auth/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("second-admin-no-invite", null)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(post("/auth/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("second-admin", "PARKASSIST-INVITE-2026")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INVITATION_INVALID"));

        verify(facilityRepository, never()).save(any(Facility.class));
        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void productionOnboardingConsumesDatabaseInvitationOnlyOnce() throws Exception {
        when(facilityRepository.count()).thenReturn(1L);
        Invitation invitation = new Invitation(
                "INV-ONE-TIME", null, UserRole.ADMIN, "existing-admin", Instant.now().plusSeconds(3600));
        // A pre-approved invitation creates the facility immediately; it may be used only once.
        invitation.configure(1, false, null, null);
        when(invitationRepository.findByCodeForUpdate("INV-ONE-TIME")).thenReturn(Optional.of(invitation));
        when(facilityRepository.save(any(Facility.class))).thenReturn(facility);
        when(userRepository.saveAndFlush(any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(passwordEncoder.encode("SecurePass123")).thenReturn("hashed-password");

        mockMvc.perform(post("/auth/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("invited-admin", "INV-ONE-TIME")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/auth/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("replayed-admin", "INV-ONE-TIME")))
                .andExpect(status().isForbidden());
    }

    @Test
    void concurrentInitialOnboardingCreatesOnlyOneFacilityAndAdmin() throws Exception {
        AtomicBoolean facilityCreated = new AtomicBoolean();
        when(facilityRepository.count()).thenAnswer(invocation -> facilityCreated.get() ? 1L : 0L);
        when(facilityRepository.save(any(Facility.class))).thenAnswer(invocation -> {
            facilityCreated.set(true);
            return facility;
        });
        when(userRepository.saveAndFlush(any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(passwordEncoder.encode("SecurePass123")).thenReturn("hashed-password");

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = executor.submit(() -> onboardAfter(start, "first-admin"));
            Future<Boolean> second = executor.submit(() -> onboardAfter(start, "second-admin"));
            start.countDown();
            org.junit.jupiter.api.Assertions.assertNotEquals(first.get(), second.get());
        } finally {
            executor.shutdownNow();
        }

        verify(facilityRepository, times(1)).save(any(Facility.class));
        verify(userRepository, times(1)).saveAndFlush(any(User.class));
    }

    private boolean onboardAfter(CountDownLatch start, String username) throws Exception {
        start.await();
        try {
            onboardingService.registerFacilityAndAdmin(new RegisterFacilityAdminRequest(
                    "New Facility", FacilityType.PRIVATE, "123 Main Street", 120,
                    "Facility Owner", username, "SecurePass123", "SecurePass123", null));
            return true;
        } catch (ForbiddenException exception) {
            return false;
        }
    }

    private String requestJson(String username, String invitationCode) {
        String invitation = invitationCode == null ? ""
                : ",\"invitationCode\":\"" + invitationCode + "\"";
        return """
                {
                  "facilityName":"New Facility",
                  "facilityType":"PRIVATE",
                  "address":"123 Main Street",
                  "holdTimeoutSeconds":120,
                  "adminName":"Facility Owner",
                  "username":"%s",
                  "password":"SecurePass123",
                  "confirmPassword":"SecurePass123"%s
                }
                """.formatted(username, invitation);
    }
}
