package com.parkassist.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.parkassist.auth.dto.LoginRequest;
import com.parkassist.auth.dto.RegisterFacilityAdminRequest;
import com.parkassist.auth.dto.RegisterFacilityAdminResponse;
import com.parkassist.auth.entity.PasswordResetToken;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.PasswordResetTokenRepository;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.auth.service.AuthenticationService;
import com.parkassist.auth.service.InvitationService;
import com.parkassist.auth.service.LoginRateLimiterService;
import com.parkassist.auth.service.OnboardingService;
import com.parkassist.facility.entity.FacilityType;
import com.parkassist.facility.repository.FacilityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthenticationWorkflowTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OnboardingService onboardingService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FacilityRepository facilityRepository;

    @Autowired
    private InvitationService invitationService;

    @Autowired
    private AuthenticationService authenticationService;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private LoginRateLimiterService loginRateLimiterService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        // Clear rate limiter memory state between test runs
    }

    private String getValidInviteCodeIfNeeded() {
        if (facilityRepository.count() > 0) {
            return invitationService.createInvitation(
                    new com.parkassist.auth.dto.CreateInvitationRequest(null, com.parkassist.auth.entity.UserRole.ADMIN, 72),
                    "test-admin").code();
        }
        return null;
    }

    private RegisterFacilityAdminResponse onboard(String username) {
        String inviteCode = getValidInviteCodeIfNeeded();
        return onboardingService.registerFacilityAndAdmin(new RegisterFacilityAdminRequest(
                "Facility " + username, FacilityType.PRIVATE, "123 Main St", 60,
                "Owner", username, "TestPassword@123", "TestPassword@123", inviteCode));
    }

    @Test
    void onboardingLoginAndCurrentUserWork() throws Exception {
        String username = "owner-" + UUID.randomUUID();
        String password = "TestPassword@123";
        String inviteCode = getValidInviteCodeIfNeeded();

        String onboarding = """
                {
                  "facilityName":"Test Facility",
                  "facilityType":"MALL",
                  "address":"123 Main St",
                  "holdTimeoutSeconds":60,
                  "adminName":"Test Owner",
                  "username":"%s",
                  "password":"%s",
                  "confirmPassword":"%s"
                  %s
                }
                """.formatted(username, password, password,
                inviteCode != null ? ",\"invitationCode\":\"" + inviteCode + "\"" : "");

        mockMvc.perform(post("/auth/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(onboarding))
                .andExpect(status().isCreated());
        assertFalse(userRepository.findByUsername(username).orElseThrow().isMfaEnabled());

        String login = """
                {"username":"%s","password":"%s"}
                """.formatted(username, password);

        var loginResult = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(login))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andReturn();

        String token = com.jayway.jsonpath.JsonPath.read(loginResult.getResponse().getContentAsString(), "$.token");
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.facilityId").isNotEmpty());

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"username\":\"%s\",\"password\":\"wrong-password\"}").formatted(username)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateUsernameReturns409Conflict() throws Exception {
        String username = "dup-user-" + UUID.randomUUID();
        onboard(username);

        String inviteCode = getValidInviteCodeIfNeeded();
        String secondOnboarding = """
                {
                  "facilityName":"Second Facility",
                  "facilityType":"MALL",
                  "address":"456 Secondary St",
                  "holdTimeoutSeconds":120,
                  "adminName":"Another Owner",
                  "username":"%s",
                  "password":"TestPassword@123",
                  "confirmPassword":"TestPassword@123"
                  %s
                }
                """.formatted(username, inviteCode != null ? ",\"invitationCode\":\"" + inviteCode + "\"" : "");

        mockMvc.perform(post("/auth/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondOnboarding))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_USERNAME"));
    }

    @Test
    void invalidFieldLengthsAndMissingAddressReturn400() throws Exception {
        // Missing address
        String missingAddress = """
                {
                  "facilityName":"Valid Facility",
                  "facilityType":"MALL",
                  "address":"",
                  "adminName":"Owner",
                  "username":"user-%s",
                  "password":"TestPassword@123"
                }
                """.formatted(UUID.randomUUID());
        mockMvc.perform(post("/auth/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(missingAddress))
                .andExpect(status().isBadRequest());

        // Invalid hold timeout (< 30)
        String invalidHoldLow = """
                {
                  "facilityName":"Valid Facility",
                  "facilityType":"MALL",
                  "address":"123 Main St",
                  "holdTimeoutSeconds":15,
                  "adminName":"Owner",
                  "username":"user-%s",
                  "password":"TestPassword@123"
                }
                """.formatted(UUID.randomUUID());
        mockMvc.perform(post("/auth/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidHoldLow))
                .andExpect(status().isBadRequest());

        // Invalid hold timeout (> 600)
        String invalidHoldHigh = """
                {
                  "facilityName":"Valid Facility",
                  "facilityType":"MALL",
                  "address":"123 Main St",
                  "holdTimeoutSeconds":900,
                  "adminName":"Owner",
                  "username":"user-%s",
                  "password":"TestPassword@123"
                }
                """.formatted(UUID.randomUUID());
        mockMvc.perform(post("/auth/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidHoldHigh))
                .andExpect(status().isBadRequest());

        // Login with excessive username length (> 100)
        String excessiveUsername = "a".repeat(105);
        String excessiveLogin = """
                {"username":"%s","password":"SomePassword1"}
                """.formatted(excessiveUsername);
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(excessiveLogin))
                .andExpect(status().isBadRequest());
    }

    @Test
    void firstAdminOnlyEnforcedWhenFacilityExists() throws Exception {
        // Ensure at least one facility exists
        String existingAdmin = "admin-" + UUID.randomUUID();
        onboard(existingAdmin);

        assertTrue(facilityRepository.count() > 0);

        // Attempt onboarding without invitation code -> 403 Forbidden
        String publicAttempt = """
                {
                  "facilityName":"Unauthorized Facility",
                  "facilityType":"COMMERCIAL",
                  "address":"789 Blocked Rd",
                  "holdTimeoutSeconds":60,
                  "adminName":"Blocked Admin",
                  "username":"blocked-%s",
                  "password":"TestPassword@123",
                  "confirmPassword":"TestPassword@123"
                }
                """.formatted(UUID.randomUUID());

        mockMvc.perform(post("/auth/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(publicAttempt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void repeatedFailedLoginsTriggerCaptchaAndRateLimit() throws Exception {
        String testUser = "ratelimit-user-" + UUID.randomUUID();
        onboard(testUser);

        String badLogin = """
                {"username":"%s","password":"WrongPassword123"}
                """.formatted(testUser);

        // Attempts 1 and 2: normal 401 Unauthorized
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(badLogin))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(badLogin))
                .andExpect(status().isUnauthorized());

        // Attempt 3: 400 Bad Request with CAPTCHA required (count reaches 3)
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(badLogin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CAPTCHA_REQUIRED"))
                .andExpect(jsonPath("$.details.challengeId").isNotEmpty())
                .andExpect(jsonPath("$.details.question").isNotEmpty());

        // Attempts 4 and 5: CAPTCHA still required (count reaches 5)
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(badLogin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CAPTCHA_REQUIRED"));
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(badLogin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CAPTCHA_REQUIRED"));

        // Attempt 6: 429 Rate limit lockout
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(badLogin))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));
    }

    @Test
    void serverSideLogoutRevokesJwtToken() throws Exception {
        String username = "logout-user-" + UUID.randomUUID();
        onboard(username);

        String login = """
                {"username":"%s","password":"TestPassword@123"}
                """.formatted(username);

        var res = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(login))
                .andExpect(status().isOk())
                .andReturn();
        String token = com.jayway.jsonpath.JsonPath.read(res.getResponse().getContentAsString(), "$.token");

        // Verify token works
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Logout
        mockMvc.perform(post("/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Logged out successfully."));

        // Verify revoked token is now rejected with 401
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenRefreshWorkflow() throws Exception {
        String username = "refresh-user-" + UUID.randomUUID();
        onboard(username);

        String login = """
                {"username":"%s","password":"TestPassword@123"}
                """.formatted(username);

        var loginRes = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(login))
                .andExpect(status().isOk())
                .andReturn();
        String refreshToken = com.jayway.jsonpath.JsonPath.read(loginRes.getResponse().getContentAsString(), "$.refreshToken");

        // Refresh token
        var refreshRes = mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();

        String newAccessToken = com.jayway.jsonpath.JsonPath.read(refreshRes.getResponse().getContentAsString(), "$.token");

        // New access token works
        mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + newAccessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void passwordResetWorkflow() throws Exception {
        String username = "reset-user-" + UUID.randomUUID();
        onboard(username);

        // Request reset
        var resetRes = mockMvc.perform(post("/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String rawToken = com.jayway.jsonpath.JsonPath.read(resetRes.getResponse().getContentAsString(), "$.resetToken");

        // Confirm reset with new password
        String confirmPayload = """
                {
                  "token":"%s",
                  "newPassword":"BrandNewPass@2026",
                  "confirmPassword":"BrandNewPass@2026"
                }
                """.formatted(rawToken);

        mockMvc.perform(post("/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(confirmPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Password has been reset successfully. Please sign in with your new password."));

        // Login with old password fails (401)
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"TestPassword@123\"}"))
                .andExpect(status().isUnauthorized());

        // Login with new password succeeds (200)
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"BrandNewPass@2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void inactiveUserCannotLogin() throws Exception {
        String username = "inactive-" + UUID.randomUUID();
        onboard(username);
        var user = userRepository.findByUsername(username).orElseThrow();
        user.setActive(false);

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"username\":\"%s\",\"password\":\"TestPassword@123\"}").formatted(username)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void persistedUsersHaveNonNullMfaValues() {
        Long nullMfaCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE mfa_enabled IS NULL", Long.class);

        assertEquals(0L, nullMfaCount);
    }

    @Test
    void unauthenticatedRequestsUseTheStandardErrorBody() throws Exception {
        mockMvc.perform(get("/facilities/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Authentication is required."));
    }

    @Test
    void adminConfigurationIsRoleAndFacilityScoped() throws Exception {
        String ownerA = "owner-a-" + UUID.randomUUID();
        String ownerB = "owner-b-" + UUID.randomUUID();
        onboard(ownerA);
        onboard(ownerB);
        String tokenA = authenticationService.login(new LoginRequest(ownerA, "TestPassword@123")).token();
        String tokenB = authenticationService.login(new LoginRequest(ownerB, "TestPassword@123")).token();

        String areaRequest = """
                {"name":"Floor 1","areaType":"SLOT_BASED","maxCapacity":null,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                """;
        var created = mockMvc.perform(post("/parking-areas")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(areaRequest))
                .andExpect(status().isCreated())
                .andReturn();
        String areaId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(put("/parking-areas/" + areaId)
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(areaRequest))
                .andExpect(status().isNotFound());

        String entryUsername = "entry-" + UUID.randomUUID();
        String staffRequest = """
                {"name":"Entry Operator","username":"%s","password":"TestPassword@123","role":"STAFF_ENTRY","shiftZone":"Gate A"}
                """.formatted(entryUsername);
        mockMvc.perform(post("/staff")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(staffRequest))
                .andExpect(status().isCreated());
        assertFalse(userRepository.findByUsername(entryUsername).orElseThrow().isMfaEnabled());
        String staffToken = authenticationService.login(new LoginRequest(entryUsername, "TestPassword@123")).token();
        mockMvc.perform(post("/parking-areas")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(areaRequest))
                .andExpect(status().isForbidden());
    }
}
