package com.parkassist.platform;

import com.jayway.jsonpath.JsonPath;
import com.parkassist.TestSuperAdmins;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.platform.service.SuperAdminBootstrapService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end Super Admin platform behaviour, authorisation and facility isolation. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SuperAdminPlatformIntegrationTests {
    private static final String PASSWORD = "Facility#2026";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private FacilityRepository facilityRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private SuperAdminBootstrapService bootstrapService;
    @PersistenceContext private EntityManager entityManager;

    private User superAdmin;
    private String superToken;

    @BeforeEach
    void setUp() throws Exception {
        superAdmin = TestSuperAdmins.create(userRepository, passwordEncoder);
        superToken = superLogin(superAdmin.getUsername(), TestSuperAdmins.PASSWORD);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Authentication and route protection
    // ---------------------------------------------------------------------------------------------------------

    @Test
    void superAdminLoginIsSeparateAndProtected() throws Exception {
        // Valid platform login returns a facility-less session
        mockMvc.perform(get("/auth/me").header("Authorization", bearer(superToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SUPER_ADMIN"))
                .andExpect(jsonPath("$.facilityId").doesNotExist());
        // Wrong password
        mockMvc.perform(post("/auth/super-admin/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(superAdmin.getUsername(), "Wrong#Password1")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        // Platform administrators cannot use the facility login
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(superAdmin.getUsername(), TestSuperAdmins.PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USE_PLATFORM_LOGIN"));

        Facility facility = registerFacility("Isolation North", "Pune", "north-admin-" + suffix());
        String facilityAdmin = adminOf(facility);
        // Facility administrators cannot use the platform login
        mockMvc.perform(post("/auth/super-admin/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(facilityAdmin, PASSWORD)))
                .andExpect(status().isUnauthorized());
        String adminToken = login(facilityAdmin);
        // ...nor any platform route
        for (String path : List.of("/platform/overview", "/platform/facilities", "/platform/admins", "/platform/invitations",
                "/platform/audit-logs", "/platform/settings", "/platform/analytics", "/platform/registrations")) {
            mockMvc.perform(get(path).header("Authorization", bearer(adminToken))).andExpect(status().isForbidden());
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        // Super Admins cannot operate facility consoles
        mockMvc.perform(get("/parking-areas").header("Authorization", bearer(superToken))).andExpect(status().isForbidden());

        flush();
        Integer failures = jdbcTemplate.queryForObject(
                "select count(*) from platform_audit_logs where action = 'LOGIN_FAILED' and actor_username = ?", Integer.class, superAdmin.getUsername());
        assertTrue(failures >= 1, "failed platform login is audited");
        Integer successes = jdbcTemplate.queryForObject(
                "select count(*) from platform_audit_logs where action = 'LOGIN_SUCCEEDED' and actor_user_id = ?", Integer.class, superAdmin.getId());
        assertTrue(successes >= 1);

        // Logout revokes the access token and is audited
        mockMvc.perform(post("/auth/logout").header("Authorization", bearer(superToken))).andExpect(status().isOk());
        mockMvc.perform(get("/platform/overview").header("Authorization", bearer(superToken))).andExpect(status().isUnauthorized());
    }

    @Test
    void bootstrapCreatesOnlyOneSuperAdminAndValidatesInput() throws Exception {
        Facility facility = facilityRepository.saveAndFlush(new Facility("Bootstrap Check " + suffix(),
                com.parkassist.facility.entity.FacilityType.OTHER, "1 Test Road", 120));
        String existingAdmin = userRepository.saveAndFlush(new User(facility, "taken-" + suffix(), passwordEncoder.encode(PASSWORD),
                UserRole.ADMIN, "Existing Admin", null)).getUsername();
        jdbcTemplate.update("update platform_settings set super_admin_bootstrapped_at = null where id = 1");
        // The setUp administrator already exists, so bootstrap refuses to create another one.
        assertEquals(SuperAdminBootstrapService.Outcome.ALREADY_PROVISIONED,
                bootstrapService.provision("second-root", "Another#Strong2026", "Second"));
        // Remove the test's own platform administrator (inside this rolled-back transaction) to exercise first-time creation.
        entityManager.flush();
        entityManager.clear();
        jdbcTemplate.update("delete from refresh_tokens where user_id = ?", superAdmin.getId());
        jdbcTemplate.update("delete from users where id = ?", superAdmin.getId());
        jdbcTemplate.update("update platform_settings set super_admin_bootstrapped_at = null where id = 1");
        assertEquals(SuperAdminBootstrapService.Outcome.WEAK_PASSWORD, bootstrapService.provision("root-admin", "short", null));
        assertEquals(SuperAdminBootstrapService.Outcome.INVALID_USERNAME, bootstrapService.provision("bad name!", "Valid#Password2026", null));
        assertEquals(SuperAdminBootstrapService.Outcome.USERNAME_TAKEN, bootstrapService.provision(existingAdmin, "Valid#Password2026", null));
        assertEquals(UserRole.ADMIN, userRepository.findByUsername(existingAdmin).orElseThrow().getRole(), "existing account untouched");
        assertEquals(SuperAdminBootstrapService.Outcome.CREATED, bootstrapService.provision("root-" + suffix(), "Valid#Password2026", "Root"));
        assertEquals(SuperAdminBootstrapService.Outcome.ALREADY_PROVISIONED, bootstrapService.provision("root-" + suffix(), "Valid#Password2026", "Root"));
        flush();
        Integer events = jdbcTemplate.queryForObject("select count(*) from platform_audit_logs where action = 'SUPER_ADMIN_BOOTSTRAPPED' and details not like '%Valid#Password%'", Integer.class);
        assertTrue(events >= 1);
    }

    // ---------------------------------------------------------------------------------------------------------
    // Facility registration
    // ---------------------------------------------------------------------------------------------------------

    @Test
    void superAdminRegistersFacilityWithValidationAndDuplicateChecks() throws Exception {
        String admin = "reg-admin-" + suffix();
        String json = mockMvc.perform(post("/platform/facilities").header("Authorization", bearer(superToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(registration("City Centre Plaza", "Mumbai", admin)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary.status").value("ACTIVE"))
                .andExpect(jsonPath("$.summary.code", containsString("FAC-")))
                .andExpect(jsonPath("$.summary.registrationSource").value("SUPER_ADMIN"))
                .andExpect(jsonPath("$.summary.admins[0].username").value(admin))
                .andExpect(jsonPath("$.contactEmail").value("ops@plaza.example"))
                .andReturn().getResponse().getContentAsString();
        String facilityId = JsonPath.read(json, "$.summary.id");
        // The new administrator signs in straight into the new facility
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(credentials(admin, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.facilityId").value(facilityId));

        // Invalid data
        mockMvc.perform(post("/platform/facilities").header("Authorization", bearer(superToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"facility\":{\"name\":\"\",\"facilityType\":\"MALL\",\"address\":\"x\",\"contactEmail\":\"not-an-email\"},\"newAdmin\":null}"))
                .andExpect(status().isBadRequest());
        // No administrator at all
        mockMvc.perform(post("/platform/facilities").header("Authorization", bearer(superToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"facility\":{\"name\":\"Orphan Lot\",\"facilityType\":\"MALL\",\"address\":\"1 Main Road\"}}"))
                .andExpect(status().isUnprocessableEntity());
        // Duplicate facility (same name, same city)
        mockMvc.perform(post("/platform/facilities").header("Authorization", bearer(superToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(registration("city centre plaza", "MUMBAI", "other-" + suffix())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_FACILITY"));
        // Duplicate username
        mockMvc.perform(post("/platform/facilities").header("Authorization", bearer(superToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(registration("Harbour Deck", "Mumbai", admin)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_USERNAME"));

        flush();
        Integer audited = jdbcTemplate.queryForObject("select count(*) from platform_audit_logs where action = 'FACILITY_REGISTERED' and facility_id = ?::uuid",
                Integer.class, facilityId);
        assertEquals(1, audited);
        Integer passwordsLogged = jdbcTemplate.queryForObject("select count(*) from platform_audit_logs where details like ?", Integer.class, "%" + PASSWORD + "%");
        assertEquals(0, passwordsLogged);
    }

    @Test
    void invitationRegistrationWaitsForApprovalAndCreatesAssignmentOnApproval() throws Exception {
        String code = invitation(1, true);
        String username = "pending-" + suffix();
        String result = mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON)
                        .content(onboarding("Lakeside Mall Parking", "Nashik", username, code)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.facilityId").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String requestId = JsonPath.read(result, "$.requestId");
        // No account or facility exists before approval
        assertTrue(userRepository.findByUsername(username).isEmpty());
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(credentials(username, PASSWORD)))
                .andExpect(status().isUnauthorized());
        // A second registration for the same username is refused while pending
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON)
                        .content(onboarding("Another Lot", "Nashik", username, invitation(1, true))))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/platform/registrations").param("status", "PENDING").header("Authorization", bearer(superToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", hasItem(requestId)));
        String approved = mockMvc.perform(post("/platform/registrations/{id}/approve", requestId).header("Authorization", bearer(superToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Documents verified\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.facilityCode", containsString("FAC-")))
                .andReturn().getResponse().getContentAsString();
        String facilityId = JsonPath.read(approved, "$.facilityId");
        // Approving twice is refused
        mockMvc.perform(post("/platform/registrations/{id}/approve", requestId).header("Authorization", bearer(superToken)))
                .andExpect(status().isConflict());

        User admin = userRepository.findByUsername(username).orElseThrow();
        assertEquals(UserRole.ADMIN, admin.getRole());
        flush();
        Integer assignment = jdbcTemplate.queryForObject("select count(*) from facility_admin_assignments where user_id = ? and facility_id = ?::uuid",
                Integer.class, admin.getId(), facilityId);
        assertEquals(1, assignment);
        String hash = jdbcTemplate.queryForObject("select admin_password_hash from facility_registration_requests where id = ?::uuid", String.class, requestId);
        assertEquals(null, hash, "stored password hash is cleared after the decision");
        // The applicant signs in with the password they chose
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(credentials(username, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.facilityId").value(facilityId));

        // Rejection
        String rejectedUser = "rejected-" + suffix();
        String rejected = mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON)
                        .content(onboarding("Riverside Lot", "Nashik", rejectedUser, invitation(1, true))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String rejectedId = JsonPath.read(rejected, "$.requestId");
        mockMvc.perform(post("/platform/registrations/{id}/reject", rejectedId).header("Authorization", bearer(superToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"no\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/platform/registrations/{id}/reject", rejectedId).header("Authorization", bearer(superToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Address could not be verified\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        assertTrue(userRepository.findByUsername(rejectedUser).isEmpty());
    }

    // ---------------------------------------------------------------------------------------------------------
    // Invitations
    // ---------------------------------------------------------------------------------------------------------

    @Test
    void invitationCodesEnforceExpiryRevocationAndUsageLimits() throws Exception {
        // Valid pre-approved code activates immediately
        String valid = invitation(1, false);
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON)
                        .content(onboarding("Valid Code Lot", "Indore", "valid-" + suffix(), valid)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        // Single-use code cannot be reused
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON)
                        .content(onboarding("Reuse Lot", "Indore", "reuse-" + suffix(), valid)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("already been used")));

        // Expired
        String expired = invitation(5, true);
        flush();
        jdbcTemplate.update("update invitations set expires_at = now() - interval '1 hour' where code = ?", expired);
        entityManager.clear();
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON)
                        .content(onboarding("Expired Lot", "Indore", "expired-" + suffix(), expired)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("expired")));

        // Revoked
        String revokedJson = mockMvc.perform(post("/platform/invitations").header("Authorization", bearer(superToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"maxUses\":3,\"requiresApproval\":true,\"intendedFor\":\"Metro Malls\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.intendedFor").value("Metro Malls"))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(post("/platform/invitations/{id}/revoke", (String) JsonPath.read(revokedJson, "$.id")).header("Authorization", bearer(superToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"));
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON)
                        .content(onboarding("Revoked Lot", "Indore", "revoked-" + suffix(), JsonPath.read(revokedJson, "$.code"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("revoked")));

        // Usage limit of 2
        String limited = invitation(2, true);
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON)
                            .content(onboarding("Limited Lot " + i, "Bhopal", "limited-" + i + "-" + suffix(), limited)))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON)
                        .content(onboarding("Limited Lot 3", "Bhopal", "limited-3-" + suffix(), limited)))
                .andExpect(status().isForbidden());
        // Out-of-range limits are rejected
        mockMvc.perform(post("/platform/invitations").header("Authorization", bearer(superToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"maxUses\":0}"))
                .andExpect(status().isBadRequest());

        // Facility administrators cannot create invitations
        String adminToken = login(adminOf(registerFacilityDirect()));
        mockMvc.perform(post("/platform/invitations").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"maxUses\":1}"))
                .andExpect(status().isForbidden());

        flush();
        Integer denied = jdbcTemplate.queryForObject("select count(*) from platform_audit_logs where action = 'INVITATION_USE_DENIED'", Integer.class);
        assertTrue(denied >= 3);
        Integer leaked = jdbcTemplate.queryForObject("select count(*) from platform_audit_logs where details like ?", Integer.class, "%" + valid + "%");
        assertEquals(0, leaked, "invitation codes are never written to the audit log");
    }

    // ---------------------------------------------------------------------------------------------------------
    // Facility isolation, assignments, suspension
    // ---------------------------------------------------------------------------------------------------------

    @Test
    void facilityAdminsAreIsolatedAndAssignmentsTakeEffectImmediately() throws Exception {
        Facility a = registerFacility("Alpha Parking", "Delhi", "alpha-" + suffix());
        Facility b = registerFacility("Beta Parking", "Delhi", "beta-" + suffix());
        String tokenA = login(adminOf(a));
        String tokenB = login(adminOf(b));
        String areaB = createArea(tokenB, "Beta Deck");

        // A cannot see or touch B's data, whatever IDs it sends
        mockMvc.perform(get("/parking-areas").header("Authorization", bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem(areaB))));
        mockMvc.perform(get("/parking-areas/{id}", areaB).header("Authorization", bearer(tokenA))).andExpect(status().isNotFound());
        mockMvc.perform(put("/parking-areas/{id}", areaB).header("Authorization", bearer(tokenA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hijacked\",\"areaType\":\"SLOT_BASED\",\"supportsEv\":false,\"supportedCategories\":[\"FOUR_WHEELER\"]}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/platform/facilities/{id}", b.getId()).header("Authorization", bearer(tokenA))).andExpect(status().isForbidden());
        mockMvc.perform(post("/auth/switch-facility").header("Authorization", bearer(tokenA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"facilityId\":\"" + b.getId() + "\"}"))
                .andExpect(status().isForbidden());
        // A cannot assign itself to B
        UUID adminAId = userRepository.findByUsername(adminOf(a)).orElseThrow().getId();
        mockMvc.perform(put("/platform/admins/{id}/assignments", adminAId).header("Authorization", bearer(tokenA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"facilityIds\":[\"" + a.getId() + "\",\"" + b.getId() + "\"]}"))
                .andExpect(status().isForbidden());

        // Super Admin sees both
        mockMvc.perform(get("/platform/facilities/{id}", a.getId()).header("Authorization", bearer(superToken))).andExpect(status().isOk());
        mockMvc.perform(get("/platform/facilities/{id}", b.getId()).header("Authorization", bearer(superToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.areas[0].name").value("Beta Deck"));

        // Super Admin assigns A to B as well
        mockMvc.perform(put("/platform/admins/{id}/assignments", adminAId).header("Authorization", bearer(superToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"facilityIds\":[\"" + a.getId() + "\",\"" + b.getId() + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.admin.facilities.length()").value(2));
        mockMvc.perform(get("/auth/facilities").header("Authorization", bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        String switched = mockMvc.perform(post("/auth/switch-facility").header("Authorization", bearer(tokenA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"facilityId\":\"" + b.getId() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.facilityId").value(b.getId().toString()))
                .andReturn().getResponse().getContentAsString();
        String tokenAinB = JsonPath.read(switched, "$.token");
        mockMvc.perform(get("/parking-areas/{id}", areaB).header("Authorization", bearer(tokenAinB))).andExpect(status().isOk());

        // Removing the assignment revokes access immediately, even for an unexpired token
        mockMvc.perform(put("/platform/admins/{id}/assignments", adminAId).header("Authorization", bearer(superToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"facilityIds\":[\"" + a.getId() + "\"]}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/parking-areas").header("Authorization", bearer(tokenAinB)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("FACILITY_ACCESS_REVOKED"));
        mockMvc.perform(get("/parking-areas").header("Authorization", bearer(tokenA))).andExpect(status().isOk());

        // Facility admins cannot create Super Admin (or admin) accounts through staff management
        mockMvc.perform(post("/staff").header("Authorization", bearer(tokenA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sneaky\",\"username\":\"sneaky-" + suffix() + "\",\"password\":\"Sneaky123\",\"role\":\"SUPER_ADMIN\"}"))
                .andExpect(status().isConflict());
        flush();
        Integer audit = jdbcTemplate.queryForObject("select count(*) from platform_audit_logs where action = 'FACILITY_ADMIN_ASSIGNMENTS_CHANGED' and entity_id = ?",
                Integer.class, adminAId.toString());
        assertEquals(2, audit);
    }

    @Test
    void suspendingFacilityAndDeactivatingAdminBlockAccess() throws Exception {
        Facility facility = registerFacility("Gamma Parking", "Jaipur", "gamma-" + suffix());
        String admin = adminOf(facility);
        String token = login(admin);

        mockMvc.perform(post("/platform/facilities/{id}/status", facility.getId()).header("Authorization", bearer(superToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(post("/platform/facilities/{id}/status", facility.getId()).header("Authorization", bearer(superToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\",\"reason\":\"Licence renewal pending\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
        mockMvc.perform(get("/parking-areas").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("FACILITY_UNAVAILABLE"));
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(credentials(admin, PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FACILITY_UNAVAILABLE"));
        mockMvc.perform(get("/public/facilities")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem(facility.getId().toString()))));
        mockMvc.perform(get("/availability/public/{id}", facility.getId())).andExpect(status().isNotFound());

        mockMvc.perform(post("/platform/facilities/{id}/status", facility.getId()).header("Authorization", bearer(superToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        String fresh = login(admin);
        mockMvc.perform(get("/parking-areas").header("Authorization", bearer(fresh))).andExpect(status().isOk());
        mockMvc.perform(get("/public/facilities").param("q", "gamma")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(facility.getId().toString())));

        UUID adminId = userRepository.findByUsername(admin).orElseThrow().getId();
        mockMvc.perform(post("/platform/admins/{id}/status", adminId).header("Authorization", bearer(superToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false,\"reason\":\"Left the company\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.admin.active").value(false));
        mockMvc.perform(get("/parking-areas").header("Authorization", bearer(fresh)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(credentials(admin, PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void superAdminCreatesFacilityAdminForMultipleFacilities() throws Exception {
        Facility one = registerFacility("Delta One", "Kochi", "delta1-" + suffix());
        Facility two = registerFacility("Delta Two", "Kochi", "delta2-" + suffix());
        String username = "multi-" + suffix();
        mockMvc.perform(post("/platform/admins").header("Authorization", bearer(superToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"account":{"name":"Regional Manager","username":"%s","password":"%s"},"facilityIds":["%s","%s"]}
                                """.formatted(username, PASSWORD, one.getId(), two.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.admin.facilities.length()").value(2))
                .andExpect(jsonPath("$.admin.facilities[0].home").value(true));
        mockMvc.perform(post("/platform/admins").header("Authorization", bearer(superToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":{\"name\":\"No Facility\",\"username\":\"nf-" + suffix() + "\",\"password\":\"" + PASSWORD + "\"},\"facilityIds\":[]}"))
                .andExpect(status().isBadRequest());
        String token = login(username);
        mockMvc.perform(get("/auth/facilities").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/platform/admins").param("q", username).header("Authorization", bearer(superToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void existingAdminWithoutAssignmentRowKeepsAccess() throws Exception {
        // Accounts created before assignments existed still reach their own facility.
        Facility facility = registerFacilityDirect();
        User legacy = userRepository.saveAndFlush(new User(facility, "legacy-" + suffix(), passwordEncoder.encode(PASSWORD), UserRole.ADMIN, "Legacy", null));
        String token = login(legacy.getUsername());
        mockMvc.perform(get("/facilities/me").header("Authorization", bearer(token))).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------------------------------------------------
    // Overview, analytics, audit, settings
    // ---------------------------------------------------------------------------------------------------------

    @Test
    void overviewAnalyticsAuditAndSettingsUseRealRecords() throws Exception {
        Facility facility = registerFacility("Epsilon Parking", "Surat", "eps-" + suffix());
        long facilities = facilityRepository.count();
        mockMvc.perform(get("/platform/overview").header("Authorization", bearer(superToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kpis.totalFacilities").value((int) facilities))
                .andExpect(jsonPath("$.kpis.facilityAdmins", greaterThanOrEqualTo(1)));
        mockMvc.perform(get("/platform/analytics").param("facilityIds", facility.getId().toString()).header("Authorization", bearer(superToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kpis.facilitiesInScope").value(1))
                .andExpect(jsonPath("$.series.length()").value(30))
                .andExpect(jsonPath("$.facilityComparison[0].name").value("Epsilon Parking"));
        mockMvc.perform(get("/platform/analytics").param("from", "2026-02-01").param("to", "2026-01-01").header("Authorization", bearer(superToken)))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(get("/platform/facilities").param("q", "epsilon").header("Authorization", bearer(superToken)))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].admins.length()").value(1));
        mockMvc.perform(get("/platform/facilities").param("city", "surat").param("status", "ACTIVE").header("Authorization", bearer(superToken)))
                .andExpect(jsonPath("$.items[*].id", hasItem(facility.getId().toString())));

        mockMvc.perform(get("/platform/audit-logs").param("action", "FACILITY_REGISTERED").param("facilityId", facility.getId().toString())
                        .header("Authorization", bearer(superToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].actorUsername").value(superAdmin.getUsername()));

        // Audit records cannot be altered or deleted
        flush();
        assertThrows(Exception.class, () -> jdbcTemplate.update("update platform_audit_logs set details = 'tampered'"));
    }

    @Test
    void settingsCanCloseInvitationRegistration() throws Exception {
        String code = invitation(1, false);
        mockMvc.perform(put("/platform/settings").header("Authorization", bearer(superToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"invitationRegistrationEnabled\":false,\"defaultInvitationExpiryHours\":48,\"maxInvitationUses\":10,\"supportEmail\":\"help@parkassist.example\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invitationRegistrationEnabled").value(false));
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON)
                        .content(onboarding("Closed Lot", "Agra", "closed-" + suffix(), code)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REGISTRATION_CLOSED"));
        mockMvc.perform(post("/platform/invitations").header("Authorization", bearer(superToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"maxUses\":11}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(put("/platform/settings").header("Authorization", bearer(superToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"invitationRegistrationEnabled\":true,\"defaultInvitationExpiryHours\":0,\"maxInvitationUses\":10}"))
                .andExpect(status().isBadRequest());
        assertFalse(code.isBlank());
    }

    // ---------------------------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------------------------

    private Facility registerFacility(String name, String city, String adminUsername) throws Exception {
        String json = mockMvc.perform(post("/platform/facilities").header("Authorization", bearer(superToken)).contentType(MediaType.APPLICATION_JSON)
                        .content(registration(name, city, adminUsername)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return facilityRepository.findById(UUID.fromString(JsonPath.read(json, "$.summary.id"))).orElseThrow();
    }

    private Facility registerFacilityDirect() throws Exception {
        return registerFacility("Direct " + suffix(), "Chennai", "direct-" + suffix());
    }

    private String adminOf(Facility facility) {
        return jdbcTemplate.queryForObject("""
                select u.username from facility_admin_assignments a join users u on u.id = a.user_id
                where a.facility_id = ? order by a.assigned_at limit 1""", String.class, facility.getId());
    }

    private String createArea(String token, String name) throws Exception {
        String json = mockMvc.perform(post("/parking-areas").header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"areaType\":\"SLOT_BASED\",\"supportsEv\":false,\"supportedCategories\":[\"FOUR_WHEELER\"],\"featureIds\":[]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    private String invitation(int maxUses, boolean requiresApproval) throws Exception {
        String json = mockMvc.perform(post("/platform/invitations").header("Authorization", bearer(superToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"maxUses\":" + maxUses + ",\"requiresApproval\":" + requiresApproval + ",\"expiresInHours\":24}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.code");
    }

    private static String registration(String name, String city, String adminUsername) {
        return """
                {"facility":{"name":"%s","facilityType":"MALL","address":"12 Station Road","holdTimeoutSeconds":120,"city":"%s",
                 "state":"Maharashtra","postalCode":"400001","contactPhone":"+91 98200 12345","contactEmail":"ops@plaza.example",
                 "totalCapacity":250,"floors":3,"operatingHours":"6 am - 11 pm","description":"Multi-level parking"},
                 "newAdmin":{"name":"Facility Manager","username":"%s","password":"%s"}}
                """.formatted(name, city, adminUsername, PASSWORD);
    }

    private static String onboarding(String name, String city, String username, String code) {
        return """
                {"facilityName":"%s","facilityType":"COMMERCIAL","address":"45 Ring Road","holdTimeoutSeconds":120,"adminName":"Owner",
                 "username":"%s","password":"%s","confirmPassword":"%s","invitationCode":"%s","city":"%s","state":"MP",
                 "postalCode":"452001","contactPhone":"0731 400 1000","contactEmail":"owner@lot.example","totalCapacity":80,"floors":1}
                """.formatted(name, username, PASSWORD, PASSWORD, code, city);
    }

    private String superLogin(String username, String password) throws Exception {
        String json = mockMvc.perform(post("/auth/super-admin/login").contentType(MediaType.APPLICATION_JSON).content(credentials(username, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("SUPER_ADMIN"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.token");
    }

    private String login(String username) throws Exception {
        String json = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(credentials(username, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.token");
    }

    private static String credentials(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    private void flush() {
        entityManager.flush();
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }
}
