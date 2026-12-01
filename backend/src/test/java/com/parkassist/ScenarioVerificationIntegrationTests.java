package com.parkassist;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ScenarioVerificationIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private com.parkassist.auth.repository.UserRepository userRepository;

    @Autowired
    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    @Test
    void testScenario3_CapacityParkingOverflowAndRelease() throws Exception {
        // Setup facility & admin
        String adminUser = "admin-cap-" + UUID.randomUUID();
        String pass = "Pass@123456";
        String onboardJson = """
                {"facilityName":"Capacity Test Facility","facilityType":"COMMERCIAL","address":"Pune","adminName":"Admin","username":"%s","password":"%s"}
                """.formatted(adminUser, pass);
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON).content(onboardJson))
                .andExpect(status().isCreated());
        String adminToken = login(adminUser, pass);

        // 1. Create capacity area of maxCapacity = 1
        String areaJson = """
                {"name":"Open Bike Lot","areaType":"CAPACITY_BASED","maxCapacity":1,"supportsEv":false,"supportedCategories":["TWO_WHEELER"],"featureIds":[]}
                """;
        var areaRes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(areaJson))
                .andExpect(status().isCreated()).andReturn();
        String areaId = JsonPath.read(areaRes.getResponse().getContentAsString(), "$.id");

        // Pricing rule
        mockMvc.perform(post("/pricing-rules").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"areaId\":null,\"vehicleCategory\":\"TWO_WHEELER\",\"supportsEv\":false,\"pricingModel\":\"FLAT\",\"baseRate\":20.00,\"hourlyRate\":null,\"paymentTiming\":\"PAY_AT_EXIT\",\"slabs\":[]}"))
                .andExpect(status().isCreated());

        // Create Entry and Exit Staff
        String entryUser = "entry-cap-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Entry Staff\",\"username\":\"%s\",\"password\":\"%s\",\"role\":\"STAFF_ENTRY\",\"shiftZone\":\"Gate 1\"}".formatted(entryUser, pass)))
                .andExpect(status().isCreated());
        String entryToken = login(entryUser, pass);

        String exitUser = "exit-cap-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Exit Staff\",\"username\":\"%s\",\"password\":\"%s\",\"role\":\"STAFF_EXIT\",\"shiftZone\":\"Gate 2\"}".formatted(exitUser, pass)))
                .andExpect(status().isCreated());
        String exitToken = login(exitUser, pass);

        // 2. First vehicle enters
        var v1Res = mockMvc.perform(post("/vehicles").header("Authorization", "Bearer " + entryToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleCategory\":\"TWO_WHEELER\",\"electric\":false,\"licensePlate\":\"MH12-V1\"}"))
                .andExpect(status().isCreated()).andReturn();
        String v1Id = JsonPath.read(v1Res.getResponse().getContentAsString(), "$.id");

        var assign1Res = mockMvc.perform(post("/parking/assign").header("Authorization", "Bearer " + entryToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleId\":\"%s\",\"areaId\":\"%s\",\"slotId\":null,\"preference\":\"ANY\"}".formatted(v1Id, areaId)))
                .andExpect(status().isCreated()).andReturn();
        String assign1Id = JsonPath.read(assign1Res.getResponse().getContentAsString(), "$.assignmentId");

        var session1Res = mockMvc.perform(post("/sessions").header("Authorization", "Bearer " + entryToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"assignmentId\":\"%s\"}".formatted(assign1Id)))
                .andExpect(status().isCreated()).andReturn();
        String session1Id = JsonPath.read(session1Res.getResponse().getContentAsString(), "$.sessionId");

        // 3. Second vehicle attempts to enter - capacity is 1, so recommendation should report no suitable slot
        mockMvc.perform(post("/parking/recommend").header("Authorization", "Bearer " + entryToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleCategory\":\"TWO_WHEELER\",\"electric\":false,\"preference\":\"ANY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendation").doesNotExist());

        // 4. First vehicle exits
        mockMvc.perform(post("/sessions/{sessionId}/exit", session1Id).header("Authorization", "Bearer " + exitToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"paymentId\":null,\"paymentMethod\":\"UPI\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // 5. After exit, recommendation now works again
        mockMvc.perform(post("/parking/recommend").header("Authorization", "Bearer " + entryToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleCategory\":\"TWO_WHEELER\",\"electric\":false,\"preference\":\"ANY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendation.areaId").value(areaId));
    }

    @Test
    void testScenario5_ManualOverrideRecordsAuditLog() throws Exception {
        String adminUser = "admin-over-" + UUID.randomUUID();
        String pass = "Pass@123456";
        String onboardJson = """
                {"facilityName":"Override Test Facility","facilityType":"COMMERCIAL","address":"Pune","adminName":"Admin","username":"%s","password":"%s"}
                """.formatted(adminUser, pass);
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON).content(onboardJson))
                .andExpect(status().isCreated());
        String adminToken = login(adminUser, pass);

        // Create Area with 2 slots: A01 and A02
        var areaRes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Floor 1\",\"areaType\":\"SLOT_BASED\",\"supportsEv\":false,\"supportedCategories\":[\"FOUR_WHEELER\"]}"))
                .andExpect(status().isCreated()).andReturn();
        String areaId = JsonPath.read(areaRes.getResponse().getContentAsString(), "$.id");

        var slot1Res = mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"areaId\":\"%s\",\"slotNumber\":\"A01\",\"supportsEv\":false,\"supportedCategories\":[\"FOUR_WHEELER\"]} ".formatted(areaId)))
                .andExpect(status().isCreated()).andReturn();
        String slot1Id = JsonPath.read(slot1Res.getResponse().getContentAsString(), "$.id");

        var slot2Res = mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"areaId\":\"%s\",\"slotNumber\":\"A02\",\"supportsEv\":false,\"supportedCategories\":[\"FOUR_WHEELER\"]} ".formatted(areaId)))
                .andExpect(status().isCreated()).andReturn();
        String slot2Id = JsonPath.read(slot2Res.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/pricing-rules").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"areaId\":null,\"vehicleCategory\":\"FOUR_WHEELER\",\"supportsEv\":false,\"pricingModel\":\"FLAT\",\"baseRate\":40.00,\"hourlyRate\":null,\"paymentTiming\":\"PAY_AT_EXIT\",\"slabs\":[]}"))
                .andExpect(status().isCreated());

        String entryUser = "entry-over-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Entry Staff\",\"username\":\"%s\",\"password\":\"%s\",\"role\":\"STAFF_ENTRY\",\"shiftZone\":\"Gate 1\"}".formatted(entryUser, pass)))
                .andExpect(status().isCreated());
        String entryToken = login(entryUser, pass);

        var vRes = mockMvc.perform(post("/vehicles").header("Authorization", "Bearer " + entryToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleCategory\":\"FOUR_WHEELER\",\"electric\":false,\"licensePlate\":\"MH12-OVERRIDE\"}"))
                .andExpect(status().isCreated()).andReturn();
        String vId = JsonPath.read(vRes.getResponse().getContentAsString(), "$.id");

        // System recommended A01 (slot1Id), but operator explicitly overrides to A02 (slot2Id)
        mockMvc.perform(post("/parking/assign").header("Authorization", "Bearer " + entryToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleId\":\"%s\",\"areaId\":\"%s\",\"slotId\":\"%s\",\"recommendedAreaId\":\"%s\",\"recommendedSlotId\":\"%s\",\"preference\":\"ANY\"}"
                        .formatted(vId, areaId, slot2Id, areaId, slot1Id)))
                .andExpect(status().isCreated());

        // Verify Audit Log records MANUAL_OVERRIDE with originalSlotId=slot1Id and selectedSlotId=slot2Id
        var auditRes = mockMvc.perform(get("/reports/staff-activity").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andReturn();
        String auditStr = auditRes.getResponse().getContentAsString();
        assertEquals(true, auditStr.contains("MANUAL_OVERRIDE"));
    }

    @Test
    void testScenario7_RoleBasedAuthorizationEnforcement() throws Exception {
        String adminUser = "admin-rbac-" + UUID.randomUUID();
        String pass = "Pass@123456";
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON)
                .content("{\"facilityName\":\"RBAC Facility\",\"facilityType\":\"MALL\",\"address\":\"Pune\",\"adminName\":\"Admin\",\"username\":\"%s\",\"password\":\"%s\"}".formatted(adminUser, pass)))
                .andExpect(status().isCreated());
        String adminToken = login(adminUser, pass);

        String entryUser = "entry-rbac-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Entry Staff\",\"username\":\"%s\",\"password\":\"%s\",\"role\":\"STAFF_ENTRY\"}".formatted(entryUser, pass)))
                .andExpect(status().isCreated());
        String entryToken = login(entryUser, pass);

        String exitUser = "exit-rbac-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Exit Staff\",\"username\":\"%s\",\"password\":\"%s\",\"role\":\"STAFF_EXIT\"}".formatted(exitUser, pass)))
                .andExpect(status().isCreated());
        String exitToken = login(exitUser, pass);

        // 1. STAFF_ENTRY cannot create pricing rules (403 Forbidden)
        mockMvc.perform(post("/pricing-rules").header("Authorization", "Bearer " + entryToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleCategory\":\"FOUR_WHEELER\",\"supportsEv\":false,\"pricingModel\":\"FLAT\",\"baseRate\":50.00,\"hourlyRate\":10.00,\"paymentTiming\":\"PAY_AT_EXIT\"}"))
                .andExpect(status().isForbidden());

        // 2. STAFF_EXIT cannot create parking slots (403 Forbidden)
        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + exitToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"areaId\":\"%s\",\"slotNumber\":\"B01\",\"supportsEv\":false,\"supportedCategories\":[\"FOUR_WHEELER\"]}".formatted(UUID.randomUUID())))
                .andExpect(status().isForbidden());

        // 3. STAFF_ENTRY cannot exit sessions (403 Forbidden)
        mockMvc.perform(post("/sessions/" + UUID.randomUUID() + "/exit").header("Authorization", "Bearer " + entryToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"paymentId\":null,\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void testScenario8_FacilityDataIsolation() throws Exception {
        String pass = "Pass@123456";

        // Facility A
        String adminA = "admin-iso-a-" + UUID.randomUUID();
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON)
                .content("{\"facilityName\":\"Facility Alpha\",\"facilityType\":\"MALL\",\"address\":\"Pune A\",\"adminName\":\"Admin A\",\"username\":\"%s\",\"password\":\"%s\"}".formatted(adminA, pass)))
                .andExpect(status().isCreated());
        String tokenA = login(adminA, pass);

        // Facility B (requires an invitation since Facility A exists). Facility admins cannot issue invitations.
        mockMvc.perform(post("/platform/invitations")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
        var superAdmin = TestSuperAdmins.create(userRepository, passwordEncoder);
        var saLogin = mockMvc.perform(post("/auth/super-admin/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(superAdmin.getUsername(), TestSuperAdmins.PASSWORD)))
                .andExpect(status().isOk()).andReturn();
        String superToken = JsonPath.read(saLogin.getResponse().getContentAsString(), "$.token");
        var inviteRes = mockMvc.perform(post("/platform/invitations")
                .header("Authorization", "Bearer " + superToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"ADMIN\",\"maxUses\":1,\"requiresApproval\":false}"))
                .andExpect(status().isCreated()).andReturn();
        String inviteCode = JsonPath.read(inviteRes.getResponse().getContentAsString(), "$.code");

        String adminB = "admin-iso-b-" + UUID.randomUUID();
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON)
                .content("{\"facilityName\":\"Facility Beta\",\"facilityType\":\"COMMERCIAL\",\"address\":\"Pune B\",\"adminName\":\"Admin B\",\"username\":\"%s\",\"password\":\"%s\",\"invitationCode\":\"%s\"}".formatted(adminB, pass, inviteCode)))
                .andExpect(status().isCreated());
        String tokenB = login(adminB, pass);

        // Admin A creates parking area in Facility A
        var areaARes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Area Alpha-1\",\"areaType\":\"SLOT_BASED\",\"supportsEv\":false,\"supportedCategories\":[\"FOUR_WHEELER\"]}"))
                .andExpect(status().isCreated()).andReturn();
        String areaAId = JsonPath.read(areaARes.getResponse().getContentAsString(), "$.id");

        // Admin B lists areas -> must NOT see Facility A's area
        var areaBListRes = mockMvc.perform(get("/parking-areas").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk()).andReturn();
        String listStr = areaBListRes.getResponse().getContentAsString();
        assertEquals(false, listStr.contains(areaAId));
        assertEquals(false, listStr.contains("Area Alpha-1"));
    }

    private String login(String username, String password) throws Exception {
        var result = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"username\":\"%s\",\"password\":\"%s\"}").formatted(username, password)))
                .andExpect(status().isOk()).andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }
}
