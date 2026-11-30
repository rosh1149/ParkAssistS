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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PayAtEntryWorkflowIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private com.parkassist.facility.repository.FacilityRepository facilityRepository;

    @Autowired
    private com.parkassist.auth.service.InvitationService invitationService;

    @Autowired
    private com.parkassist.parking.repository.ParkingSessionRepository sessionRepository;

    private void setupFacility(String adminUsername, String password) throws Exception {
        String invite = facilityRepository.count() > 0
                ? invitationService.createInvitation(new com.parkassist.auth.dto.CreateInvitationRequest(null, com.parkassist.auth.entity.UserRole.ADMIN, 72), "system").code()
                : null;
        String onboarding = invite != null ? """
                {"facilityName":"Pay At Entry Facility","facilityType":"MALL","address":"Test City","adminName":"Manager","username":"%s","password":"%s","invitationCode":"%s"}
                """.formatted(adminUsername, password, invite)
                : """
                {"facilityName":"Pay At Entry Facility","facilityType":"MALL","address":"Test City","adminName":"Manager","username":"%s","password":"%s"}
                """.formatted(adminUsername, password);
        mockMvc.perform(post("/auth/onboarding").contentType(MediaType.APPLICATION_JSON).content(onboarding))
                .andExpect(status().isCreated());
    }

    @Test
    void payAtEntryWorkflowEndToEnd() throws Exception {
        String adminUsername = "admin-pae-" + UUID.randomUUID();
        String password = "test-password-123";
        setupFacility(adminUsername, password);
        String adminToken = login(adminUsername, password);

        // 1. Create Parking Area and Slot
        String areaRequest = """
                {"name":"Ground Floor","areaType":"SLOT_BASED","maxCapacity":null,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                """;
        var areaResult = mockMvc.perform(post("/parking-areas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(areaRequest))
                .andExpect(status().isCreated()).andReturn();
        String areaId = JsonPath.read(areaResult.getResponse().getContentAsString(), "$.id");

        String slotRequest = """
                {"areaId":"%s","slotNumber":"G-01","supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                """.formatted(areaId);
        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(slotRequest))
                .andExpect(status().isCreated());

        // 2. Configure Pricing Rule with PAY_AT_ENTRY
        String pricingRuleRequest = """
                {"areaId":null,"vehicleCategory":"FOUR_WHEELER","supportsEv":false,"pricingModel":"FLAT","baseRate":60.00,"hourlyRate":null,"paymentTiming":"PAY_AT_ENTRY","slabs":[]}
                """;
        mockMvc.perform(post("/pricing-rules").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(pricingRuleRequest))
                .andExpect(status().isCreated());

        // 3. Create Entry and Exit Staff
        String entryUsername = "entry-pae-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Entry Staff\",\"username\":\"%s\",\"password\":\"%s\",\"role\":\"STAFF_ENTRY\"}".formatted(entryUsername, password)))
                .andExpect(status().isCreated());
        String entryToken = login(entryUsername, password);

        String exitUsername = "exit-pae-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Exit Staff\",\"username\":\"%s\",\"password\":\"%s\",\"role\":\"STAFF_EXIT\"}".formatted(exitUsername, password)))
                .andExpect(status().isCreated());
        String exitToken = login(exitUsername, password);

        // 4. Vehicle 1 arrives: Get recommendation and verify PAY_AT_ENTRY timing & price
        var recResult = mockMvc.perform(post("/parking/recommend").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCategory\":\"FOUR_WHEELER\",\"electric\":false,\"preference\":\"ANY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendation.slotNumber").value("G-01"))
                .andExpect(jsonPath("$.recommendation.paymentTiming").value("PAY_AT_ENTRY"))
                .andExpect(jsonPath("$.recommendation.estimatedPrice").value(60.0))
                .andReturn();
        String slotId = JsonPath.read(recResult.getResponse().getContentAsString(), "$.recommendation.slotId");

        // 5. Create Vehicle & Assign
        var vehicleResult = mockMvc.perform(post("/vehicles").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCategory\":\"FOUR_WHEELER\",\"electric\":false,\"licensePlate\":\"PA-ENTRY-1\"}"))
                .andExpect(status().isCreated()).andReturn();
        String vehicleId = JsonPath.read(vehicleResult.getResponse().getContentAsString(), "$.id");

        String assignmentRequest = """
                {"vehicleId":"%s","areaId":"%s","slotId":"%s","preference":"ANY"}
                """.formatted(vehicleId, areaId, slotId);
        var assignResult = mockMvc.perform(post("/parking/assign").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON).content(assignmentRequest))
                .andExpect(status().isCreated()).andReturn();
        String assignmentId = JsonPath.read(assignResult.getResponse().getContentAsString(), "$.assignmentId");

        // 6. Create Session
        var entryResult = mockMvc.perform(post("/sessions").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignmentId\":\"%s\"}".formatted(assignmentId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.paymentTiming").value("PAY_AT_ENTRY"))
                .andExpect(jsonPath("$.entryFee").value(60.0))
                .andReturn();
        String sessionId = JsonPath.read(entryResult.getResponse().getContentAsString(), "$.sessionId");
        String ticketNumber = JsonPath.read(entryResult.getResponse().getContentAsString(), "$.ticket.ticketNumber");

        // 7. Record Payment at Entry
        var paymentResult = mockMvc.perform(post("/payments").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":\"%s\",\"paymentMethod\":\"UPI\"}".formatted(sessionId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(60.0))
                .andExpect(jsonPath("$.paymentStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.paymentMethod").value("UPI"))
                .andReturn();
        String paymentId = JsonPath.read(paymentResult.getResponse().getContentAsString(), "$.id");

        // 8. Exit Staff looks up active ticket
        mockMvc.perform(get("/tickets/{ticketNumber}", ticketNumber).header("Authorization", "Bearer " + exitToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentTiming").value("PAY_AT_ENTRY"))
                .andExpect(jsonPath("$.paymentStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.paymentMethod").value("UPI"))
                .andExpect(jsonPath("$.paymentId").value(paymentId))
                .andExpect(jsonPath("$.paidAmount").value(60.0));

        // 9. Exit Staff cannot collect payment again at exit
        mockMvc.perform(post("/sessions/{sessionId}/exit", sessionId).header("Authorization", "Bearer " + exitToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":null,\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isConflict());

        // 10. Exit Staff completes exit with paymentId
        mockMvc.perform(post("/sessions/{sessionId}/exit", sessionId).header("Authorization", "Bearer " + exitToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":\"%s\",\"paymentMethod\":null}".formatted(paymentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.amountPaid").value(60.0));

        // 11. Check Report revenue includes the Pay-at-Entry 60.00
        mockMvc.perform(get("/reports/summary").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupiedCapacity").value(0))
                .andExpect(jsonPath("$.availableCapacity").value(1))
                .andExpect(jsonPath("$.revenueToday").value(60.0));
    }

    @Test
    void payAtEntryWithInlinePaymentDuringSessionCreation() throws Exception {
        String adminUsername = "admin-inline-" + UUID.randomUUID();
        String password = "test-password-123";
        setupFacility(adminUsername, password);
        String adminToken = login(adminUsername, password);

        // Area & Slot
        String areaRequest = """
                {"name":"Main Lot","areaType":"SLOT_BASED","maxCapacity":null,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                """;
        var areaResult = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(areaRequest))
                .andExpect(status().isCreated()).andReturn();
        String areaId = JsonPath.read(areaResult.getResponse().getContentAsString(), "$.id");

        String slotRequest = """
                {"areaId":"%s","slotNumber":"M-01","supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                """.formatted(areaId);
        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(slotRequest))
                .andExpect(status().isCreated());

        // Pricing Rule: PAY_AT_ENTRY 40.00 FLAT
        mockMvc.perform(post("/pricing-rules").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"areaId\":null,\"vehicleCategory\":\"FOUR_WHEELER\",\"supportsEv\":false,\"pricingModel\":\"FLAT\",\"baseRate\":40.00,\"hourlyRate\":null,\"paymentTiming\":\"PAY_AT_ENTRY\",\"slabs\":[]}"))
                .andExpect(status().isCreated());

        // Staff
        String entryUsername = "entry-inl-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Entry Staff\",\"username\":\"%s\",\"password\":\"%s\",\"role\":\"STAFF_ENTRY\"}".formatted(entryUsername, password)))
                .andExpect(status().isCreated());
        String entryToken = login(entryUsername, password);

        String exitUsername = "exit-inl-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Exit Staff\",\"username\":\"%s\",\"password\":\"%s\",\"role\":\"STAFF_EXIT\"}".formatted(exitUsername, password)))
                .andExpect(status().isCreated());
        String exitToken = login(exitUsername, password);

        // Vehicle & Assignment
        var vResult = mockMvc.perform(post("/vehicles").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCategory\":\"FOUR_WHEELER\",\"electric\":false,\"licensePlate\":\"INLINE-1\"}"))
                .andExpect(status().isCreated()).andReturn();
        String vehicleId = JsonPath.read(vResult.getResponse().getContentAsString(), "$.id");

        var recResult = mockMvc.perform(post("/parking/recommend").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCategory\":\"FOUR_WHEELER\",\"electric\":false,\"preference\":\"ANY\"}"))
                .andExpect(status().isOk()).andReturn();
        String slotId = JsonPath.read(recResult.getResponse().getContentAsString(), "$.recommendation.slotId");

        var assignResult = mockMvc.perform(post("/parking/assign").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":\"%s\",\"areaId\":\"%s\",\"slotId\":\"%s\",\"preference\":\"ANY\"}".formatted(vehicleId, areaId, slotId)))
                .andExpect(status().isCreated()).andReturn();
        String assignmentId = JsonPath.read(assignResult.getResponse().getContentAsString(), "$.assignmentId");

        // Create Session with inline paymentMethod = CASH
        var entryResult = mockMvc.perform(post("/sessions").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignmentId\":\"%s\",\"paymentMethod\":\"CASH\"}".formatted(assignmentId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.paymentTiming").value("PAY_AT_ENTRY"))
                .andExpect(jsonPath("$.payment.amount").value(40.0))
                .andExpect(jsonPath("$.payment.paymentStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.payment.paymentMethod").value("CASH"))
                .andReturn();
        String sessionId = JsonPath.read(entryResult.getResponse().getContentAsString(), "$.sessionId");

        // Exit without passing paymentId explicitly (auto-resolves completed payment)
        mockMvc.perform(post("/sessions/{sessionId}/exit", sessionId).header("Authorization", "Bearer " + exitToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":null,\"paymentMethod\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.amountPaid").value(40.0));
    }

    @Test
    void payAtEntryWithEstimatedDurationHourlyOvertimeAndRefund() throws Exception {
        String adminUsername = "admin-hourly-" + UUID.randomUUID();
        String password = "test-password-123";
        setupFacility(adminUsername, password);
        String adminToken = login(adminUsername, password);

        // Area & 2 Slots
        String areaRequest = """
                {"name":"Hourly Lot","areaType":"SLOT_BASED","maxCapacity":null,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"],"featureIds":[]}
                """;
        var areaResult = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(areaRequest))
                .andExpect(status().isCreated()).andReturn();
        String areaId = JsonPath.read(areaResult.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"areaId\":\"%s\",\"slotNumber\":\"H-01\",\"supportsEv\":false,\"supportedCategories\":[\"FOUR_WHEELER\"],\"featureIds\":[]}".formatted(areaId)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"areaId\":\"%s\",\"slotNumber\":\"H-02\",\"supportsEv\":false,\"supportedCategories\":[\"FOUR_WHEELER\"],\"featureIds\":[]}".formatted(areaId)))
                .andExpect(status().isCreated());

        // Pricing Rule: HOURLY Base 30, Hourly 20, PAY_AT_ENTRY
        mockMvc.perform(post("/pricing-rules").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"areaId\":null,\"vehicleCategory\":\"FOUR_WHEELER\",\"supportsEv\":false,\"pricingModel\":\"HOURLY\",\"baseRate\":30.00,\"hourlyRate\":20.00,\"paymentTiming\":\"PAY_AT_ENTRY\",\"slabs\":[]}"))
                .andExpect(status().isCreated());

        // Staff
        String entryUsername = "entry-hr-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Entry Staff\",\"username\":\"%s\",\"password\":\"%s\",\"role\":\"STAFF_ENTRY\"}".formatted(entryUsername, password)))
                .andExpect(status().isCreated());
        String entryToken = login(entryUsername, password);

        String exitUsername = "exit-hr-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Exit Staff\",\"username\":\"%s\",\"password\":\"%s\",\"role\":\"STAFF_EXIT\"}".formatted(exitUsername, password)))
                .andExpect(status().isCreated());
        String exitToken = login(exitUsername, password);

        // ---------------- CASE 1: OVERTIME (Expected 3 hrs = ₹90, actual 3h 45m = 4 billed hrs = ₹110, diff = ₹20) ----------------
        var v1Result = mockMvc.perform(post("/vehicles").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCategory\":\"FOUR_WHEELER\",\"electric\":false,\"licensePlate\":\"OVERTIME-1\"}"))
                .andExpect(status().isCreated()).andReturn();
        String v1Id = JsonPath.read(v1Result.getResponse().getContentAsString(), "$.id");

        var rec1Result = mockMvc.perform(post("/parking/recommend").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCategory\":\"FOUR_WHEELER\",\"electric\":false,\"preference\":\"ANY\",\"expectedDurationMinutes\":180}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendation.estimatedPrice").value(90.0))
                .andReturn();
        String s1Id = JsonPath.read(rec1Result.getResponse().getContentAsString(), "$.recommendation.slotId");

        var assign1Result = mockMvc.perform(post("/parking/assign").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":\"%s\",\"areaId\":\"%s\",\"slotId\":\"%s\",\"preference\":\"ANY\"}".formatted(v1Id, areaId, s1Id)))
                .andExpect(status().isCreated()).andReturn();
        String a1Id = JsonPath.read(assign1Result.getResponse().getContentAsString(), "$.assignmentId");

        // Create session with 180 min expected duration and inline payment UPI
        var session1Result = mockMvc.perform(post("/sessions").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignmentId\":\"%s\",\"paymentMethod\":\"UPI\",\"expectedDurationMinutes\":180}".formatted(a1Id)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.entryFee").value(90.0))
                .andExpect(jsonPath("$.payment.amount").value(90.0))
                .andReturn();
        String session1Id = JsonPath.read(session1Result.getResponse().getContentAsString(), "$.sessionId");
        String ticket1 = JsonPath.read(session1Result.getResponse().getContentAsString(), "$.ticket.ticketNumber");

        // Simulate 3 hours 45 minutes elapsed (225 minutes -> 4 billed hours -> 30 + 20*4 = 110)
        var s1Entity = sessionRepository.findById(UUID.fromString(session1Id)).orElseThrow();
        s1Entity.setEntryTime(java.time.Instant.now().minus(java.time.Duration.ofMinutes(225)));
        sessionRepository.saveAndFlush(s1Entity);

        // Exit staff quotes ticket 1: balanceDue should be 20.0
        mockMvc.perform(get("/tickets/{ticketNumber}", ticket1).header("Authorization", "Bearer " + exitToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paidAmount").value(90.0))
                .andExpect(jsonPath("$.calculatedCharge").value(110.0))
                .andExpect(jsonPath("$.balanceDue").value(20.0))
                .andExpect(jsonPath("$.refundDue").value(0.0))
                .andExpect(jsonPath("$.estimatedDurationMinutes").value(180));

        // Exit without paymentMethod fails because balanceDue > 0
        mockMvc.perform(post("/sessions/{sessionId}/exit", session1Id).header("Authorization", "Bearer " + exitToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":null,\"paymentMethod\":null}"))
                .andExpect(status().isConflict());

        // Exit with paymentMethod CASH collects diff of 20 and completes
        mockMvc.perform(post("/sessions/{sessionId}/exit", session1Id).header("Authorization", "Bearer " + exitToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":null,\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.amountPaid").value(110.0))
                .andExpect(jsonPath("$.refundAmount").value(0.0))
                .andExpect(jsonPath("$.totalActualCharge").value(110.0));

        // ---------------- CASE 2: REFUND (Expected 3 hrs = ₹90, actual 1h 15m = 2 billed hrs = ₹70, refund = ₹20) ----------------
        var v2Result = mockMvc.perform(post("/vehicles").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCategory\":\"FOUR_WHEELER\",\"electric\":false,\"licensePlate\":\"REFUND-1\"}"))
                .andExpect(status().isCreated()).andReturn();
        String v2Id = JsonPath.read(v2Result.getResponse().getContentAsString(), "$.id");

        var rec2Result = mockMvc.perform(post("/parking/recommend").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCategory\":\"FOUR_WHEELER\",\"electric\":false,\"preference\":\"ANY\",\"expectedDurationMinutes\":180}"))
                .andExpect(status().isOk())
                .andReturn();
        String s2Id = JsonPath.read(rec2Result.getResponse().getContentAsString(), "$.recommendation.slotId");

        var assign2Result = mockMvc.perform(post("/parking/assign").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":\"%s\",\"areaId\":\"%s\",\"slotId\":\"%s\",\"preference\":\"ANY\"}".formatted(v2Id, areaId, s2Id)))
                .andExpect(status().isCreated()).andReturn();
        String a2Id = JsonPath.read(assign2Result.getResponse().getContentAsString(), "$.assignmentId");

        var session2Result = mockMvc.perform(post("/sessions").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignmentId\":\"%s\",\"paymentMethod\":\"CARD\",\"expectedDurationMinutes\":180}".formatted(a2Id)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.entryFee").value(90.0))
                .andExpect(jsonPath("$.payment.amount").value(90.0))
                .andReturn();
        String session2Id = JsonPath.read(session2Result.getResponse().getContentAsString(), "$.sessionId");
        String ticket2 = JsonPath.read(session2Result.getResponse().getContentAsString(), "$.ticket.ticketNumber");

        // Simulate 1 hour 15 minutes elapsed (75 minutes -> 2 billed hours -> 30 + 20*2 = 70)
        var s2Entity = sessionRepository.findById(UUID.fromString(session2Id)).orElseThrow();
        s2Entity.setEntryTime(java.time.Instant.now().minus(java.time.Duration.ofMinutes(75)));
        sessionRepository.saveAndFlush(s2Entity);

        // Exit staff quotes ticket 2: balanceDue should be 0.0, refundDue should be 20.0
        mockMvc.perform(get("/tickets/{ticketNumber}", ticket2).header("Authorization", "Bearer " + exitToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paidAmount").value(90.0))
                .andExpect(jsonPath("$.calculatedCharge").value(70.0))
                .andExpect(jsonPath("$.balanceDue").value(0.0))
                .andExpect(jsonPath("$.refundDue").value(20.0))
                .andExpect(jsonPath("$.estimatedDurationMinutes").value(180));

        // Exit with paymentMethod fails because prepaid covers actual charge
        mockMvc.perform(post("/sessions/{sessionId}/exit", session2Id).header("Authorization", "Bearer " + exitToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":null,\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isConflict());

        // Exit with paymentMethod null records refund and completes
        mockMvc.perform(post("/sessions/{sessionId}/exit", session2Id).header("Authorization", "Bearer " + exitToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":null,\"paymentMethod\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.amountPaid").value(70.0))
                .andExpect(jsonPath("$.refundAmount").value(20.0))
                .andExpect(jsonPath("$.totalActualCharge").value(70.0));
    }

    private String login(String username, String password) throws Exception {
        var result = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"username\":\"%s\",\"password\":\"%s\"}").formatted(username, password)))
                .andExpect(status().isOk()).andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }
}
