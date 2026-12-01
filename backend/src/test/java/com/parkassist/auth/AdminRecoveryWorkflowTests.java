package com.parkassist.auth;

import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.audit.entity.AuditLog;
import com.parkassist.audit.repository.AuditLogRepository;
import com.parkassist.audit.service.AuditService;
import com.parkassist.auth.controller.AdminRecoveryController;
import com.parkassist.auth.dto.AdminRecoveryRequest;
import com.parkassist.auth.dto.LoginRequest;
import com.parkassist.auth.entity.AdminBootstrapState;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.AdminBootstrapStateRepository;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.auth.service.AdminBootstrapOperationLock;
import com.parkassist.auth.service.AdminRecoveryService;
import com.parkassist.auth.service.AuthenticationService;
import com.parkassist.auth.service.LoginRateLimiterService;
import com.parkassist.auth.service.MfaService;
import com.parkassist.auth.service.RefreshTokenService;
import com.parkassist.common.api.GlobalExceptionHandler;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.FacilityType;
import com.parkassist.facility.repository.FacilityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AdminRecoveryWorkflowTests {

    private static final String RECOVERY_TOKEN =
            "a-long-one-time-recovery-token-for-the-controlled-admin-bootstrap";
    private static final String PASSWORD = "ChosenSecurePassword123";

    @Mock
    private AdminBootstrapStateRepository bootstrapStateRepository;

    @Mock
    private FacilityRepository facilityRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private JwtEncoder jwtEncoder;

    @Mock
    private LoginRateLimiterService loginRateLimiterService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private MfaService mfaService;

    private final PasswordEncoder passwordEncoder =
            PasswordEncoderFactories.createDelegatingPasswordEncoder();
    private final UUID facilityId = UUID.randomUUID();
    private final Facility facility =
            new Facility("Selected Facility", FacilityType.PRIVATE, null, 120);
    private AdminBootstrapState bootstrapState;
    private AdminRecoveryService recoveryService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() throws Exception {
        setField(facility, "id", facilityId);
        bootstrapState = new AdminBootstrapState(AdminBootstrapState.SINGLETON_ID, null);
        recoveryService = new AdminRecoveryService(
                bootstrapStateRepository,
                facilityRepository,
                userRepository,
                passwordEncoder,
                new AuditService(auditLogRepository, userRepository),
                new AdminBootstrapOperationLock(),
                RECOVERY_TOKEN
        );
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminRecoveryController(recoveryService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void recoveryCreatesAdminForSelectedFacilityAuditsActionAndAllowsLogin() throws Exception {
        prepareSuccessfulRecovery();
        User existingStaff = new User(
                facility, "existing-entry", "existing-hash", UserRole.STAFF_ENTRY, "Entry Staff", "Gate A");

        mockMvc.perform(post("/auth/admin-recovery")
                        .header("X-Admin-Recovery-Token", RECOVERY_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("restored-admin")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.facilityId").value(facilityId.toString()))
                .andExpect(jsonPath("$.username").value("restored-admin"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.message")
                        .value("Administrator account created. Sign in with the password you supplied."));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        User createdAdmin = userCaptor.getValue();
        assertEquals(UserRole.ADMIN, createdAdmin.getRole());
        assertEquals(facility, createdAdmin.getFacility());
        assertEquals(facilityId, createdAdmin.getFacility().getId());
        assertTrue(passwordEncoder.matches(PASSWORD, createdAdmin.getPasswordHash()));
        assertNotEquals(PASSWORD, createdAdmin.getPasswordHash());
        assertFalse(createdAdmin.isMfaEnabled());
        assertTrue(bootstrapState.isCompleted());
        assertEquals(UserRole.STAFF_ENTRY, existingStaff.getRole());
        assertEquals("existing-hash", existingStaff.getPasswordHash());

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(auditCaptor.capture());
        AuditLog auditLog = auditCaptor.getValue();
        assertEquals(AuditActionType.ADMIN_BOOTSTRAPPED, auditLog.getActionType());
        assertEquals(facilityId, auditLog.getFacility().getId());
        assertNull(auditLog.getActorUser());
        assertFalse(auditLog.getNotes().contains(PASSWORD));

        com.parkassist.auth.service.FacilityAccessService accessService = mock(com.parkassist.auth.service.FacilityAccessService.class);
        when(accessService.loginFacility(createdAdmin)).thenReturn(facility);
        when(refreshTokenService.issue(createdAdmin, facility)).thenReturn(new com.parkassist.auth.dto.LoginResponse(
                "access-token", "refresh-token", RefreshTokenService.identity(createdAdmin, facility)));
        when(userRepository.findByUsername("restored-admin")).thenReturn(Optional.of(createdAdmin));

        AuthenticationService authenticationService = new AuthenticationService(
                userRepository,
                passwordEncoder,
                loginRateLimiterService,
                refreshTokenService,
                mfaService,
                accessService,
                mock(com.parkassist.platform.service.PlatformAuditService.class)
        );
        var loginResponse = authenticationService.login(new LoginRequest("restored-admin", PASSWORD));
        assertEquals("access-token", loginResponse.token());
        assertEquals(UserRole.ADMIN, loginResponse.user().role());
        assertEquals(facilityId, loginResponse.user().facilityId());
    }

    @Test
    void recoveryRejectsMissingOrIncorrectTokenBeforeLookingUpBootstrapState() throws Exception {
        mockMvc.perform(post("/auth/admin-recovery")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("unauthorized-admin")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(post("/auth/admin-recovery")
                        .header("X-Admin-Recovery-Token", "incorrect-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("unauthorized-admin")))
                .andExpect(status().isForbidden());

        verify(bootstrapStateRepository, never()).findSingletonForUpdate();
        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void recoveryRejectsWeakConfiguredToken() {
        assertThrows(IllegalArgumentException.class, () -> new AdminRecoveryService(
                bootstrapStateRepository,
                facilityRepository,
                userRepository,
                passwordEncoder,
                new AuditService(auditLogRepository, userRepository),
                new AdminBootstrapOperationLock(),
                "too-short"
        ));
    }

    @Test
    void recoveryIsOneTimeAndSecondRequestDoesNotCreateAnotherAdmin() throws Exception {
        prepareSuccessfulRecovery();

        mockMvc.perform(post("/auth/admin-recovery")
                        .header("X-Admin-Recovery-Token", RECOVERY_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("restored-admin")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/auth/admin-recovery")
                        .header("X-Admin-Recovery-Token", RECOVERY_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("another-admin")))
                .andExpect(status().isConflict());

        verify(userRepository, times(1)).saveAndFlush(any(User.class));
        verify(auditLogRepository, times(1)).save(any(AuditLog.class));
    }

    @Test
    void concurrentRecoveryRequestsCreateOnlyOneAdministrator() throws Exception {
        prepareSuccessfulRecovery();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = executor.submit(() -> recoverAfter(start, "first-admin"));
            Future<Boolean> second = executor.submit(() -> recoverAfter(start, "second-admin"));
            start.countDown();

            assertNotEquals(first.get(), second.get());
        } finally {
            executor.shutdownNow();
        }

        verify(userRepository, times(1)).saveAndFlush(any(User.class));
        verify(auditLogRepository, times(1)).save(any(AuditLog.class));
        verify(bootstrapStateRepository, times(2)).findSingletonForUpdate();
    }

    private boolean recoverAfter(CountDownLatch start, String username) throws Exception {
        start.await();
        try {
            recoveryService.recover(RECOVERY_TOKEN, new AdminRecoveryRequest(
                    facilityId, "Recovered Admin", username, PASSWORD));
            return true;
        } catch (ConflictException exception) {
            return false;
        }
    }

    private void prepareSuccessfulRecovery() {
        when(bootstrapStateRepository.findSingletonForUpdate()).thenReturn(Optional.of(bootstrapState));
        when(userRepository.existsByRole(UserRole.ADMIN)).thenReturn(false);
        when(facilityRepository.findById(facilityId)).thenReturn(Optional.of(facility));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            if (user.getId() == null) {
                setField(user, "id", UUID.randomUUID());
            }
            return user;
        });
        when(auditLogRepository.save(any(AuditLog.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private String requestJson(String username) {
        return """
                {
                  "facilityId":"%s",
                  "name":"Recovered Administrator",
                  "username":"%s",
                  "password":"%s"
                }
                """.formatted(facilityId, username, PASSWORD);
    }

    private static void setField(Object instance, String fieldName, Object value) throws Exception {
        Field field = instance.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(instance, value);
    }
}
