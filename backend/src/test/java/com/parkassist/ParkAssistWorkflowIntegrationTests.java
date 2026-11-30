package com.parkassist;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ParkAssistWorkflowIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void onboardingConfigurationEntryPaymentExitAndReportComplete() throws Exception {
        String adminUsername = "admin-" + UUID.randomUUID();
        String password = "test-password-123";
        String onboarding = """
                {"facilityName":"Workflow Facility","facilityType":"PRIVATE","address":"Test","adminName":"Owner","username":"%s","password":"%s"}
                """.formatted(adminUsername, password);
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON).content(onboarding))
                .andExpect(status().isCreated());
        String adminToken = login(adminUsername, password);

        var featureResult = mockMvc.perform(post("/parking-features")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"featureName\":\"Elevator\"}"))
                .andExpect(status().isCreated()).andReturn();
        String featureId = com.jayway.jsonpath.JsonPath.read(featureResult.getResponse().getContentAsString(), "$.id");

        String areaRequest = """
                {"name":"Level 1","areaType":"SLOT_BASED","maxCapacity":null,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":["%s"]}
                """.formatted(featureId);
        var areaResult = mockMvc.perform(post("/parking-areas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(areaRequest))
                .andExpect(status().isCreated()).andReturn();
        String areaId = com.jayway.jsonpath.JsonPath.read(areaResult.getResponse().getContentAsString(), "$.id");

        String slotRequest = """
                {"areaId":"%s","slotNumber":"A-1","supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":["%s"]}
                """.formatted(areaId, featureId);
        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(slotRequest))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/pricing-rules").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"areaId\":null,\"vehicleCategory\":\"FOUR_WHEELER\",\"supportsEv\":false,\"pricingModel\":\"FLAT\",\"baseRate\":50.00,\"hourlyRate\":null,\"paymentTiming\":\"PAY_AT_EXIT\",\"slabs\":[]}"))
                .andExpect(status().isCreated());

        String staffUsername = "entry-" + UUID.randomUUID();
        String staffRequest = """
                {"name":"Entry Operator","username":"%s","password":"%s","role":"STAFF_ENTRY","shiftZone":"Gate A"}
                """.formatted(staffUsername, password);
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(staffRequest))
                .andExpect(status().isCreated());
        String entryToken = login(staffUsername, password);

        var vehicleResult = mockMvc.perform(post("/vehicles").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCategory\":\"FOUR_WHEELER\",\"electric\":false,\"licensePlate\":\"TEST-PA-1\"}"))
                .andExpect(status().isCreated()).andReturn();
        String vehicleId = com.jayway.jsonpath.JsonPath.read(vehicleResult.getResponse().getContentAsString(), "$.id");

        var recommendation = mockMvc.perform(post("/parking/recommend").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"vehicleCategory\":\"FOUR_WHEELER\",\"electric\":false,\"preference\":\"FEATURE\",\"requestedFeatureId\":\"%s\"}").formatted(featureId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.recommendation.slotNumber").value("A-1")).andReturn();
        String recommendedSlotId = com.jayway.jsonpath.JsonPath.read(recommendation.getResponse().getContentAsString(), "$.recommendation.slotId");

        String assignmentRequest = """
                {"vehicleId":"%s","areaId":"%s","slotId":"%s","recommendedAreaId":"%s","recommendedSlotId":"%s","preference":"FEATURE","requestedFeatureId":"%s"}
                """.formatted(vehicleId, areaId, recommendedSlotId, areaId, recommendedSlotId, featureId);
        var assignmentResult = mockMvc.perform(post("/parking/assign").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON).content(assignmentRequest))
                .andExpect(status().isCreated()).andReturn();
        String assignmentId = com.jayway.jsonpath.JsonPath.read(assignmentResult.getResponse().getContentAsString(), "$.assignmentId");

        var entryResult = mockMvc.perform(post("/sessions").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"assignmentId\":\"%s\"}").formatted(assignmentId)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("ACTIVE")).andReturn();
        String ticketNumber = com.jayway.jsonpath.JsonPath.read(entryResult.getResponse().getContentAsString(), "$.ticket.ticketNumber");

        String exitUsername = "exit-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"name\":\"Exit Operator\",\"username\":\"%s\",\"password\":\"%s\",\"role\":\"STAFF_EXIT\",\"shiftZone\":\"Gate B\"}").formatted(exitUsername, password)))
                .andExpect(status().isCreated());
        String exitToken = login(exitUsername, password);

        var sessionResult = mockMvc.perform(get("/tickets/{ticketNumber}", ticketNumber).header("Authorization", "Bearer " + exitToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.calculatedCharge").value(50.0)).andReturn();
        String sessionId = com.jayway.jsonpath.JsonPath.read(sessionResult.getResponse().getContentAsString(), "$.sessionId");

        mockMvc.perform(post("/sessions/{sessionId}/exit", sessionId).header("Authorization", "Bearer " + exitToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":null,\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(get("/reports/summary").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupiedCapacity").value(0))
                .andExpect(jsonPath("$.availableCapacity").value(1))
                .andExpect(jsonPath("$.revenueToday").value(50.0));
    }

    private String login(String username, String password) throws Exception {
        var result = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"username\":\"%s\",\"password\":\"%s\"}").formatted(username, password)))
                .andExpect(status().isOk()).andReturn();
        return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }
}
