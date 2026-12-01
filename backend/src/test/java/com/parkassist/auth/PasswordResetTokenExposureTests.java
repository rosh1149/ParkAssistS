package com.parkassist.auth;

import com.parkassist.auth.controller.AuthController;
import com.parkassist.auth.dto.PasswordResetRequest;
import com.parkassist.auth.service.AuthenticationService;
import com.parkassist.auth.service.InvitationService;
import com.parkassist.auth.service.MfaService;
import com.parkassist.auth.service.OnboardingService;
import com.parkassist.auth.service.PasswordResetService;
import com.parkassist.auth.service.RefreshTokenService;
import com.parkassist.auth.service.TokenRevocationService;
import com.parkassist.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PasswordResetTokenExposureTests {

    @Test
    void resetTokenIsNotReturnedWhenExposureIsDisabled() {
        PasswordResetService passwordResetService = mock(PasswordResetService.class);
        when(passwordResetService.requestReset("admin")).thenReturn("unit-test-reset-token");
        AuthController controller = controller(
                passwordResetService, false, environmentFor("local-recovery"));

        Map<String, String> response = controller.requestPasswordReset(new PasswordResetRequest("admin"));

        assertFalse(response.containsKey("resetToken"));
    }

    @Test
    void productionNeverReturnsResetTokenEvenIfExposurePropertyIsEnabled() {
        PasswordResetService passwordResetService = mock(PasswordResetService.class);
        when(passwordResetService.requestReset("admin")).thenReturn("unit-test-reset-token");
        AuthController controller = controller(
                passwordResetService, true, environmentFor("prod"));

        Map<String, String> response = controller.requestPasswordReset(new PasswordResetRequest("admin"));

        assertFalse(response.containsKey("resetToken"));
    }

    @Test
    void localRecoveryReturnsResetTokenOnlyWhenExplicitlyEnabled() {
        PasswordResetService passwordResetService = mock(PasswordResetService.class);
        when(passwordResetService.requestReset("admin")).thenReturn("unit-test-reset-token");
        AuthController controller = controller(
                passwordResetService, true, environmentFor("local-recovery"));

        Map<String, String> response = controller.requestPasswordReset(new PasswordResetRequest("admin"));

        assertTrue(response.containsKey("resetToken"));
    }

    private AuthController controller(
            PasswordResetService passwordResetService,
            boolean exposeToken,
            MockEnvironment environment
    ) {
        return new AuthController(
                mock(AuthenticationService.class),
                mock(OnboardingService.class),
                mock(TokenRevocationService.class),
                mock(RefreshTokenService.class),
                passwordResetService,
                mock(MfaService.class),
                mock(com.parkassist.auth.service.AccountService.class),
                mock(UserRepository.class),
                exposeToken,
                environment
        );
    }

    private MockEnvironment environmentFor(String profile) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profile);
        return environment;
    }
}
