package com.parkassist;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests for Greedy Best-Fit Slot Allocation & Concurrency Safety.
 *
 * Validates:
 * 1. Mandatory compatibility filtering (Vehicle category, EV requirement, and availability).
 * 2. Customer preference-based ranking (Covered parking, Near Elevator, Lowest price).
 * 3. Predictable tie-breaking (Area Name ASC, Slot Number ASC).
 * 4. Concurrency safety: Row-level locking prevents two staff from holding the same slot;
 *    the second staff receives 409 with "Slot is no longer available" and can request a new recommendation.
 * 5. Temporary hold reservation and immediate receipt / ticket generation.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OptimalAllocationIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private com.parkassist.facility.repository.FacilityRepository facilityRepository;

    @Autowired
    private com.parkassist.auth.service.InvitationService invitationService;

    @Test
    void greedyBestFitMandatoryCompatibilityVehicleCategoryAndEv() throws Exception {
        String adminUsername = "admin-greedy-" + UUID.randomUUID();
        String password = "password-123";
        setupFacility(adminUsername, password);
        String adminToken = login(adminUsername, password);

        // Create Entry Staff
        String staffUsername = "staff-entry-" + UUID.randomUUID();
        String staffRequest = """
                {"username":"%s","password":"%s","name":"Staff Entry","role":"STAFF_ENTRY"}
                """.formatted(staffUsername, password);
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(staffRequest))
                .andExpect(status().isCreated());
        String staffToken = login(staffUsername, password);

        // Create Area: Ground Floor (supports FOUR_WHEELER only, not EV)
        String area1 = """
                {"name":"Ground Floor","areaType":"SLOT_BASED","maxCapacity":null,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                """;
        var area1Res = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(area1))
                .andExpect(status().isCreated()).andReturn();
        String area1Id = JsonPath.read(area1Res.getResponse().getContentAsString(), "$.id");

        // Create Slot 1: GF-01 (Regular 4-wheeler, no EV)
        String slot1 = """
                {"areaId":"%s","slotNumber":"GF-01","supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                """.formatted(area1Id);
        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(slot1)).andExpect(status().isCreated());

        // Create Area: EV Zone (supports FOUR_WHEELER and EV)
        String area2 = """
                {"name":"EV Zone","areaType":"SLOT_BASED","maxCapacity":null,"supportsEv":true,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                """;
        var area2Res = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(area2))
                .andExpect(status().isCreated()).andReturn();
        String area2Id = JsonPath.read(area2Res.getResponse().getContentAsString(), "$.id");

        // Create Slot 2: EV-01 (EV Charging 4-wheeler)
        String slot2 = """
                {"areaId":"%s","slotNumber":"EV-01","supportsEv":true,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                """.formatted(area2Id);
        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(slot2)).andExpect(status().isCreated());

        // Test Mandatory 1: EV customer arrives -> GF-01 must be EXCLUDED because it does not support EV.
        // System must recommend EV-01.
        String evReq = """
                {
                  "vehicleCategory": "FOUR_WHEELER",
                  "electric": true,
                  "preference": "ANY",
                  "requestedFeatureId": null,
                  "expectedDurationMinutes": 60
                }
                """;
        mockMvc.perform(post("/parking/recommend")
                .header("Authorization", "Bearer " + staffToken)
                .contentType(MediaType.APPLICATION_JSON).content(evReq))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendation.slotNumber", is("EV-01")))
                .andExpect(jsonPath("$.recommendation.areaName", is("EV Zone")));

        // Test Mandatory 2: Incompatible Vehicle Category (TWO_WHEELER arriving at 4-wheeler facility)
        // System must NEVER recommend an incompatible slot.
        String bikeReq = """
                {
                  "vehicleCategory": "TWO_WHEELER",
                  "electric": false,
                  "preference": "ANY",
                  "requestedFeatureId": null,
                  "expectedDurationMinutes": 60
                }
                """;
        mockMvc.perform(post("/parking/recommend")
                .header("Authorization", "Bearer " + staffToken)
                .contentType(MediaType.APPLICATION_JSON).content(bikeReq))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendation").value(nullValue()))
                .andExpect(jsonPath("$.message", containsString("No compatible parking location is currently available")));
    }

    @Test
    void greedyBestFitPreferenceRankingCustomerPreferences() throws Exception {
        String adminUsername = "admin-pref-" + UUID.randomUUID();
        String password = "password-123";
        setupFacility(adminUsername, password);
        String adminToken = login(adminUsername, password);

        String staffUsername = "staff-pref-" + UUID.randomUUID();
        String staffRequest = """
                {"username":"%s","password":"%s","name":"Staff Entry","role":"STAFF_ENTRY"}
                """.formatted(staffUsername, password);
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(staffRequest))
                .andExpect(status().isCreated());
        String staffToken = login(staffUsername, password);

        // Create Feature: Covered Parking
        String featureRequest = """
                {"featureName":"Covered Parking"}
                """;
        var featureRes = mockMvc.perform(post("/parking-features").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(featureRequest))
                .andExpect(status().isCreated()).andReturn();
        String coveredFeatureId = JsonPath.read(featureRes.getResponse().getContentAsString(), "$.id");

        // Create Area
        String area = """
                {"name":"Level 1","areaType":"SLOT_BASED","maxCapacity":null,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                """;
        var areaRes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(area))
                .andExpect(status().isCreated()).andReturn();
        String areaId = JsonPath.read(areaRes.getResponse().getContentAsString(), "$.id");

        // Slot 1: L1-01 (Standard open slot)
        String slot1 = """
                {"areaId":"%s","slotNumber":"L1-01","supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                """.formatted(areaId);
        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(slot1)).andExpect(status().isCreated());

        // Slot 2: L1-02 (Covered slot)
        String slot2 = """
                {"areaId":"%s","slotNumber":"L1-02","supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":["%s"]}
                """.formatted(areaId, coveredFeatureId);
        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(slot2)).andExpect(status().isCreated());

        // Customer requests FEATURE: Covered Parking
        String prefReq = """
                {
                  "vehicleCategory": "FOUR_WHEELER",
                  "electric": false,
                  "preference": "FEATURE",
                  "requestedFeatureId": "%s",
                  "expectedDurationMinutes": 60
                }
                """.formatted(coveredFeatureId);
        mockMvc.perform(post("/parking/recommend")
                .header("Authorization", "Bearer " + staffToken)
                .contentType(MediaType.APPLICATION_JSON).content(prefReq))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendation.slotNumber", is("L1-02")));
    }

    @Test
    void greedyBestFitPredictableTieBreaking() throws Exception {
        String adminUsername = "admin-tie-" + UUID.randomUUID();
        String password = "password-123";
        setupFacility(adminUsername, password);
        String adminToken = login(adminUsername, password);

        String staffUsername = "staff-tie-" + UUID.randomUUID();
        String staffRequest = """
                {"username":"%s","password":"%s","name":"Staff Entry","role":"STAFF_ENTRY"}
                """.formatted(staffUsername, password);
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(staffRequest))
                .andExpect(status().isCreated());
        String staffToken = login(staffUsername, password);

        // Create Area
        String area = """
                {"name":"North Deck","areaType":"SLOT_BASED","maxCapacity":null,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                """;
        var areaRes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(area))
                .andExpect(status().isCreated()).andReturn();
        String areaId = JsonPath.read(areaRes.getResponse().getContentAsString(), "$.id");

        // Insert slots in non-sorted order (Slot 3, Slot 1, Slot 2)
        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"areaId":"%s","slotNumber":"ND-03","supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                        """.formatted(areaId))).andExpect(status().isCreated());

        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"areaId":"%s","slotNumber":"ND-01","supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                        """.formatted(areaId))).andExpect(status().isCreated());

        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"areaId":"%s","slotNumber":"ND-02","supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                        """.formatted(areaId))).andExpect(status().isCreated());

        // When requesting recommendation, tie-breaking must choose ND-01 first, followed by ND-02 and ND-03
        String req = """
                {
                  "vehicleCategory": "FOUR_WHEELER",
                  "electric": false,
                  "preference": "ANY",
                  "requestedFeatureId": null,
                  "expectedDurationMinutes": 60
                }
                """;
        mockMvc.perform(post("/parking/recommend")
                .header("Authorization", "Bearer " + staffToken)
                .contentType(MediaType.APPLICATION_JSON).content(req))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendation.slotNumber", is("ND-01")))
                .andExpect(jsonPath("$.alternatives[0].slotNumber", is("ND-02")))
                .andExpect(jsonPath("$.alternatives[1].slotNumber", is("ND-03")));
    }

    @Test
    void concurrencySafetyRowLevelLockingAndReallocation() throws Exception {
        String adminUsername = "admin-conc-" + UUID.randomUUID();
        String password = "password-123";
        setupFacility(adminUsername, password);
        String adminToken = login(adminUsername, password);

        // Staff A
        String staffAUsername = "staff-a-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"%s","password":"%s","name":"Staff A","role":"STAFF_ENTRY"}
                        """.formatted(staffAUsername, password)))
                .andExpect(status().isCreated());
        String staffAToken = login(staffAUsername, password);

        // Staff B
        String staffBUsername = "staff-b-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"%s","password":"%s","name":"Staff B","role":"STAFF_ENTRY"}
                        """.formatted(staffBUsername, password)))
                .andExpect(status().isCreated());
        String staffBToken = login(staffBUsername, password);

        // Create Area and two slots: Slot 12 and Slot 13
        String areaRes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"Main Deck","areaType":"SLOT_BASED","maxCapacity":null,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                        """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String areaId = JsonPath.read(areaRes, "$.id");

        String slot12Res = mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"areaId":"%s","slotNumber":"Slot 12","supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                        """.formatted(areaId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String slot12Id = JsonPath.read(slot12Res, "$.id");

        String slot13Res = mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"areaId":"%s","slotNumber":"Slot 13","supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                        """.formatted(areaId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String slot13Id = JsonPath.read(slot13Res, "$.id");
        mockMvc.perform(post("/pricing-rules").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"areaId\":null,\"vehicleCategory\":\"FOUR_WHEELER\",\"supportsEv\":false,\"pricingModel\":\"FLAT\",\"baseRate\":40.00,\"hourlyRate\":null,\"paymentTiming\":\"PAY_AT_EXIT\",\"slabs\":[]}"))
                .andExpect(status().isCreated());

        // Create vehicle for Staff A
        var vehARes = mockMvc.perform(post("/vehicles").header("Authorization", "Bearer " + staffAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"vehicleCategory":"FOUR_WHEELER","electric":false,"licensePlate":"MH-01-A-1111"}
                        """)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String vehicleAId = JsonPath.read(vehARes, "$.id");

        // Create vehicle for Staff B
        var vehBRes = mockMvc.perform(post("/vehicles").header("Authorization", "Bearer " + staffBToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"vehicleCategory":"FOUR_WHEELER","electric":false,"licensePlate":"MH-02-B-2222"}
                        """)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String vehicleBId = JsonPath.read(vehBRes, "$.id");

        // Scenario: Staff A allocates Slot 12 first -> gets hold
        mockMvc.perform(post("/parking/assign").header("Authorization", "Bearer " + staffAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "vehicleId": "%s",
                          "areaId": "%s",
                          "slotId": "%s",
                          "preference": "ANY"
                        }
                        """.formatted(vehicleAId, areaId, slot12Id)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("HELD")))
                .andExpect(jsonPath("$.expiresAt", notNullValue()));

        // Concurrency test: Staff B tries to allocate the exact same Slot 12 at 6:05 PM
        // Staff B must receive 409 Conflict with message that Slot 12 is no longer available
        mockMvc.perform(post("/parking/assign").header("Authorization", "Bearer " + staffBToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "vehicleId": "%s",
                          "areaId": "%s",
                          "slotId": "%s",
                          "preference": "ANY"
                        }
                        """.formatted(vehicleBId, areaId, slot12Id)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("Slot 12 is no longer available. Please request a new recommendation.")));

        // Staff B immediately requests another recommendation -> gets Slot 13!
        mockMvc.perform(post("/parking/recommend").header("Authorization", "Bearer " + staffBToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "vehicleCategory": "FOUR_WHEELER",
                          "electric": false,
                          "preference": "ANY",
                          "requestedFeatureId": null,
                          "expectedDurationMinutes": 60
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendation.slotNumber", is("Slot 13")));

        // Staff B successfully allocates Slot 13
        mockMvc.perform(post("/parking/assign").header("Authorization", "Bearer " + staffBToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "vehicleId": "%s",
                          "areaId": "%s",
                          "slotId": "%s",
                          "preference": "ANY"
                        }
                        """.formatted(vehicleBId, areaId, slot13Id)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("HELD")));
    }

    @Test
    void temporaryHoldAndImmediateTicketIssuance() throws Exception {
        String adminUsername = "admin-hold-" + UUID.randomUUID();
        String password = "password-123";
        setupFacility(adminUsername, password);
        String adminToken = login(adminUsername, password);

        String staffUsername = "staff-hold-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"%s","password":"%s","name":"Staff Entry","role":"STAFF_ENTRY"}
                        """.formatted(staffUsername, password)))
                .andExpect(status().isCreated());
        String staffToken = login(staffUsername, password);

        // Create Area and Slot
        String areaRes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"Central Deck","areaType":"SLOT_BASED","maxCapacity":null,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                        """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String areaId = JsonPath.read(areaRes, "$.id");

        String slotRes = mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"areaId":"%s","slotNumber":"CD-01","supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                        """.formatted(areaId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String slotId = JsonPath.read(slotRes, "$.id");
        mockMvc.perform(post("/pricing-rules").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"areaId\":null,\"vehicleCategory\":\"FOUR_WHEELER\",\"supportsEv\":false,\"pricingModel\":\"FLAT\",\"baseRate\":40.00,\"hourlyRate\":null,\"paymentTiming\":\"PAY_AT_EXIT\",\"slabs\":[]}"))
                .andExpect(status().isCreated());

        // Create Vehicle
        var vehRes = mockMvc.perform(post("/vehicles").header("Authorization", "Bearer " + staffToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"vehicleCategory":"FOUR_WHEELER","electric":false,"licensePlate":"KA-05-MM-9999"}
                        """)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String vehicleId = JsonPath.read(vehRes, "$.id");

        // 1. Temporarily reserve it (creates 120s hold)
        var assignRes = mockMvc.perform(post("/parking/assign").header("Authorization", "Bearer " + staffToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "vehicleId": "%s",
                          "areaId": "%s",
                          "slotId": "%s",
                          "preference": "ANY"
                        }
                        """.formatted(vehicleId, areaId, slotId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("HELD")))
                .andExpect(jsonPath("$.expiresAt", notNullValue()))
                .andReturn().getResponse().getContentAsString();
        String assignmentId = JsonPath.read(assignRes, "$.assignmentId");

        // 2. Generate the parking receipt / session ticket immediately
        mockMvc.perform(post("/sessions").header("Authorization", "Bearer " + staffToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "assignmentId": "%s",
                          "paymentMethod": "UPI",
                          "expectedDurationMinutes": 120
                        }
                        """.formatted(assignmentId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticket.ticketNumber", notNullValue()))
                .andExpect(jsonPath("$.ticket.issuedAt", notNullValue()));
    }

    private void setupFacility(String adminUsername, String password) throws Exception {
        String invite = facilityRepository.count() > 0
                ? invitationService.createInvitation(new com.parkassist.auth.dto.CreateInvitationRequest(null, com.parkassist.auth.entity.UserRole.ADMIN, 72), "system").code()
                : null;
        String onboarding = invite != null ? """
                {"facilityName":"Greedy BestFit Facility","facilityType":"MALL","address":"Hangar 5","adminName":"Facility Director","username":"%s","password":"%s","invitationCode":"%s"}
                """.formatted(adminUsername, password, invite)
                : """
                {"facilityName":"Greedy BestFit Facility","facilityType":"MALL","address":"Hangar 5","adminName":"Facility Director","username":"%s","password":"%s"}
                """.formatted(adminUsername, password);
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON).content(onboarding))
                .andExpect(status().isCreated());
    }

    private String login(String username, String password) throws Exception {
        String loginPayload = """
                {"username":"%s","password":"%s"}
                """.formatted(username, password);
        var result = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(loginPayload))
                .andExpect(status().isOk()).andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }
}
