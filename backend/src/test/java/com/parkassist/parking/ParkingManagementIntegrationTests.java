package com.parkassist.parking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import com.parkassist.allocation.dto.AssignParkingRequest;
import com.parkassist.allocation.dto.AssignmentResponse;
import com.parkassist.allocation.service.AssignmentExpiryService;
import com.parkassist.allocation.service.AssignmentService;
import com.parkassist.auth.dto.LoginRequest;
import com.parkassist.auth.dto.RegisterFacilityAdminRequest;
import com.parkassist.auth.service.AuthenticationService;
import com.parkassist.auth.service.InvitationService;
import com.parkassist.auth.service.OnboardingService;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.facility.entity.FacilityType;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.parking.dto.CreateVehicleRequest;
import com.parkassist.parking.dto.VehicleResponse;
import com.parkassist.parking.entity.ParkingAreaStatus;
import com.parkassist.parking.entity.ParkingAreaType;
import com.parkassist.parking.entity.ParkingSlotStatus;
import com.parkassist.parking.entity.RequirementPreference;
import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingSlotRepository;
import com.parkassist.parking.service.EntryService;
import com.parkassist.parking.service.ExitService;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.pricing.dto.PricingRuleRequest;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.pricing.entity.PricingModel;
import com.parkassist.pricing.service.PricingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class ParkingManagementIntegrationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private OnboardingService onboardingService;
    @Autowired private AuthenticationService authenticationService;
    @Autowired private InvitationService invitationService;
    @Autowired private FacilityRepository facilityRepository;
    @Autowired private ParkingAreaRepository areaRepository;
    @Autowired private ParkingSlotRepository slotRepository;
    @Autowired private AssignmentService assignmentService;
    @Autowired private AssignmentExpiryService expiryService;
    @Autowired private EntryService entryService;
    @Autowired private ExitService exitService;
    @Autowired private PricingService pricingService;
    @Autowired private com.parkassist.parking.service.VehicleService vehicleService;

    private UUID facilityId;
    private UUID adminUserId;
    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        String username = "admin-pkg-" + UUID.randomUUID();
        String invite = facilityRepository.count() > 0
                ? invitationService.createInvitation(new com.parkassist.auth.dto.CreateInvitationRequest(null, com.parkassist.auth.entity.UserRole.ADMIN, 72), "system").code()
                : null;

        var registered = onboardingService.registerFacilityAndAdmin(new RegisterFacilityAdminRequest(
                "Parking Mgmt Facility", FacilityType.COMMERCIAL, "456 Tech Park", 60,
                "Admin User", username, "TestPassword@123", "TestPassword@123", invite));
        facilityId = registered.facilityId();
        adminUserId = registered.adminUserId();
        adminToken = authenticationService.login(new LoginRequest(username, "TestPassword@123")).token();
    }

    @Test
    void duplicateSlotNumberValidation() throws Exception {
        // Create slot-based area
        String areaPayload = """
                {"name":"Ground Floor","areaType":"SLOT_BASED","supportsEv":true,"supportedCategories":["FOUR_WHEELER"]}
                """;
        var areaRes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(areaPayload))
                .andExpect(status().isCreated()).andReturn();
        String areaId = JsonPath.read(areaRes.getResponse().getContentAsString(), "$.id");

        // Create first slot S-01
        String slotPayload = """
                {"areaId":"%s","slotNumber":"S-01","supportsEv":false,"supportedCategories":["FOUR_WHEELER"]}
                """.formatted(areaId);
        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(slotPayload))
                .andExpect(status().isCreated());

        // Attempt duplicate S-01 in same area -> 422 with DUPLICATE_SLOT_NUMBER
        mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(slotPayload))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("DUPLICATE_SLOT_NUMBER"));

        // Batch generation with overlap -> fails with DUPLICATE_SLOT_NUMBER
        String batchPayload = """
                {"areaId":"%s","prefix":"S-","count":3,"startNumber":1,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"]}
                """.formatted(areaId);
        mockMvc.perform(post("/slots/generate").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(batchPayload))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("DUPLICATE_SLOT_NUMBER"));
    }

    @Test
    void batchSlotGenerationAndHistoryTracking() throws Exception {
        String areaPayload = """
                {"name":"East Wing","areaType":"SLOT_BASED","supportsEv":true,"supportedCategories":["FOUR_WHEELER"]}
                """;
        var areaRes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(areaPayload))
                .andExpect(status().isCreated()).andReturn();
        String areaId = JsonPath.read(areaRes.getResponse().getContentAsString(), "$.id");

        // Batch generate 5 slots (EW-01 to EW-05)
        String batchPayload = """
                {"areaId":"%s","prefix":"EW-","count":5,"startNumber":1,"supportsEv":true,"supportedCategories":["FOUR_WHEELER"]}
                """.formatted(areaId);
        var batchRes = mockMvc.perform(post("/slots/generate").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(batchPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdCount").value(5))
                .andReturn();

        String firstSlotId = JsonPath.read(batchRes.getResponse().getContentAsString(), "$.slots[0].id");

        // Query history for first slot
        mockMvc.perform(get("/slots/" + firstSlotId + "/history").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].newStatus").value("AVAILABLE"))
                .andExpect(jsonPath("$[0].reason").value("Batch generated slot"));
    }

    @Test
    void blockingAndReopeningSlotsWithReason() throws Exception {
        String areaPayload = """
                {"name":"North Deck","areaType":"SLOT_BASED","supportsEv":true,"supportedCategories":["FOUR_WHEELER"]}
                """;
        var areaRes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(areaPayload))
                .andExpect(status().isCreated()).andReturn();
        String areaId = JsonPath.read(areaRes.getResponse().getContentAsString(), "$.id");

        var slotRes = mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"areaId\":\"%s\",\"slotNumber\":\"N-101\",\"supportsEv\":true,\"supportedCategories\":[\"FOUR_WHEELER\"]}".formatted(areaId)))
                .andExpect(status().isCreated()).andReturn();
        String slotId = JsonPath.read(slotRes.getResponse().getContentAsString(), "$.id");

        // Block slot with specific reason
        String blockPayload = """
                {"status":"BLOCKED","reason":"EV charger undergoing cable replacement"}
                """;
        mockMvc.perform(put("/slots/" + slotId).header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(blockPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BLOCKED"))
                .andExpect(jsonPath("$.blockedReason").value("EV charger undergoing cable replacement"));

        // Verify slot history records the block reason
        mockMvc.perform(get("/slots/" + slotId + "/history").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].previousStatus").value("AVAILABLE"))
                .andExpect(jsonPath("$[0].newStatus").value("BLOCKED"))
                .andExpect(jsonPath("$[0].reason").value("EV charger undergoing cable replacement"));

        // Reopen / unblock slot
        String reopenPayload = """
                {"status":"AVAILABLE","reason":""}
                """;
        mockMvc.perform(put("/slots/" + slotId).header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(reopenPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.blockedReason").isEmpty());

        // Verify history has 3 entries: Initial creation, Blocked, Reopened
        mockMvc.perform(get("/slots/" + slotId + "/history").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].newStatus").value("AVAILABLE"))
                .andExpect(jsonPath("$[0].previousStatus").value("BLOCKED"));
    }

    @Test
    void areaManagementDeactivationAndTypeImmutability() throws Exception {
        // Create capacity area
        String createPayload = """
                {"name":"Open Ground Lot","areaType":"CAPACITY_BASED","maxCapacity":50,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"]}
                """;
        var res = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(createPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalSpaces").value(50))
                .andExpect(jsonPath("$.availableCapacity").value(50))
                .andReturn();
        String areaId = JsonPath.read(res.getResponse().getContentAsString(), "$.id");

        // Attempt changing area type to SLOT_BASED -> should fail
        String editTypePayload = """
                {"name":"Open Ground Lot","areaType":"SLOT_BASED","supportsEv":false,"supportedCategories":["FOUR_WHEELER"]}
                """;
        mockMvc.perform(put("/parking-areas/" + areaId).header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(editTypePayload))
                .andExpect(status().isUnprocessableEntity());

        // Deactivate area
        mockMvc.perform(post("/parking-areas/" + areaId + "/deactivate").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BLOCKED"))
                .andExpect(jsonPath("$.availableCapacity").value(0))
                .andExpect(jsonPath("$.blockedSpaces").value(50));

        // Reactivate area
        mockMvc.perform(post("/parking-areas/" + areaId + "/activate").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.availableCapacity").value(50));

        // Delete area when no sessions exist -> 200 OK
        mockMvc.perform(delete("/parking-areas/" + areaId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Parking area deleted successfully."));
    }

    @Test
    void preventDeletingAreaWithActiveSessions() throws Exception {
        // Create area & pricing rule
        String areaPayload = """
                {"name":"Active Zone","areaType":"CAPACITY_BASED","maxCapacity":10,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"]}
                """;
        var areaRes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(areaPayload)).andReturn();
        String areaId = JsonPath.read(areaRes.getResponse().getContentAsString(), "$.id");

        pricingService.create(facilityId, new PricingRuleRequest(UUID.fromString(areaId),
                VehicleCategory.FOUR_WHEELER, false, PricingModel.FLAT, new BigDecimal("30.00"),
                null, PaymentTiming.PAY_AT_EXIT, null));

        // Create vehicle & session
        VehicleResponse vehicle = createVehicle("MH12AZ1111", VehicleCategory.FOUR_WHEELER, false);
        AssignmentResponse assignment = assignmentService.assign(facilityId, adminUserId,
                new AssignParkingRequest(vehicle.id(), UUID.fromString(areaId), null, UUID.fromString(areaId), null, RequirementPreference.ANY, null));
        var entry = entryService.createSession(facilityId, adminUserId, assignment.assignmentId());

        // Attempt deleting area while session is ACTIVE -> must fail with 422
        mockMvc.perform(delete("/parking-areas/" + areaId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CANNOT_DELETE_AREA"));

        // Complete checkout
        exitService.complete(facilityId, adminUserId, entry.sessionId(), null, PaymentMethod.CASH);

        // Now area deletion succeeds
        mockMvc.perform(delete("/parking-areas/" + areaId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void invalidVehicleCompatibilityRejected() throws Exception {
        // Slot only supports TWO_WHEELER, no EV
        String areaPayload = """
                {"name":"Bike Zone","areaType":"SLOT_BASED","supportsEv":false,"supportedCategories":["TWO_WHEELER"]}
                """;
        var areaRes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(areaPayload)).andReturn();
        String areaId = JsonPath.read(areaRes.getResponse().getContentAsString(), "$.id");

        var slotRes = mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"areaId\":\"%s\",\"slotNumber\":\"B-01\",\"supportsEv\":false,\"supportedCategories\":[\"TWO_WHEELER\"]}".formatted(areaId)))
                .andExpect(status().isCreated()).andReturn();
        String slotId = JsonPath.read(slotRes.getResponse().getContentAsString(), "$.id");

        // Attempt assigning a FOUR_WHEELER car to this bike slot -> ConflictException
        VehicleResponse car = createVehicle("MH12CAR1", VehicleCategory.FOUR_WHEELER, false);
        assertThrows(ConflictException.class, () ->
                assignmentService.assign(facilityId, adminUserId,
                        new AssignParkingRequest(car.id(), UUID.fromString(areaId), UUID.fromString(slotId), UUID.fromString(areaId), UUID.fromString(slotId), RequirementPreference.ANY, null)));

        // Attempt assigning an ELECTRIC bike to a non-EV area/slot -> ConflictException
        VehicleResponse evBike = createVehicle("MH12EVBIKE", VehicleCategory.TWO_WHEELER, true);
        assertThrows(ConflictException.class, () ->
                assignmentService.assign(facilityId, adminUserId,
                        new AssignParkingRequest(evBike.id(), UUID.fromString(areaId), UUID.fromString(slotId), UUID.fromString(areaId), UUID.fromString(slotId), RequirementPreference.ANY, null)));
    }

    @Test
    void capacityLimitValidationAndReleaseAfterCheckout() throws Exception {
        // Capacity-based area with max capacity = 2
        String areaPayload = """
                {"name":"Small Lot","areaType":"CAPACITY_BASED","maxCapacity":2,"supportsEv":false,"supportedCategories":["FOUR_WHEELER"]}
                """;
        var areaRes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(areaPayload)).andReturn();
        String areaId = JsonPath.read(areaRes.getResponse().getContentAsString(), "$.id");
        UUID aId = UUID.fromString(areaId);

        pricingService.create(facilityId, new PricingRuleRequest(aId,
                VehicleCategory.FOUR_WHEELER, false, PricingModel.FLAT, new BigDecimal("40.00"),
                null, PaymentTiming.PAY_AT_EXIT, null));

        VehicleResponse v1 = createVehicle("MH12V1", VehicleCategory.FOUR_WHEELER, false);
        VehicleResponse v2 = createVehicle("MH12V2", VehicleCategory.FOUR_WHEELER, false);
        VehicleResponse v3 = createVehicle("MH12V3", VehicleCategory.FOUR_WHEELER, false);

        // Assign v1 & v2 (filling the capacity of 2)
        var a1 = assignmentService.assign(facilityId, adminUserId,
                new AssignParkingRequest(v1.id(), aId, null, aId, null, RequirementPreference.ANY, null));
        var a2 = assignmentService.assign(facilityId, adminUserId,
                new AssignParkingRequest(v2.id(), aId, null, aId, null, RequirementPreference.ANY, null));

        assertEquals(2, areaRepository.findById(aId).orElseThrow().getCurrentOccupancy());

        // Attempt v3 assignment -> capacity is full, rejected with a conflict
        assertThrows(com.parkassist.common.exception.ConflictException.class, () ->
                assignmentService.assign(facilityId, adminUserId,
                        new AssignParkingRequest(v3.id(), aId, null, aId, null, RequirementPreference.ANY, null)));

        // Check in v1 and then check out v1
        var session1 = entryService.createSession(facilityId, adminUserId, a1.assignmentId());
        exitService.complete(facilityId, adminUserId, session1.sessionId(), null, PaymentMethod.CASH);

        // After checkout, capacity must be released (occupancy = 1)
        assertEquals(1, areaRepository.findById(aId).orElseThrow().getCurrentOccupancy());

        // Now v3 can be assigned successfully!
        var a3 = assignmentService.assign(facilityId, adminUserId,
                new AssignParkingRequest(v3.id(), aId, null, aId, null, RequirementPreference.ANY, null));
        assertNotNull(a3.assignmentId());
        assertEquals(2, areaRepository.findById(aId).orElseThrow().getCurrentOccupancy());
    }

    @Test
    void expiredTemporaryHoldsReleaseSlotsAutomatically() throws Exception {
        String areaPayload = """
                {"name":"Hold Area","areaType":"SLOT_BASED","supportsEv":false,"supportedCategories":["FOUR_WHEELER"]}
                """;
        var areaRes = mockMvc.perform(post("/parking-areas").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(areaPayload)).andReturn();
        String areaId = JsonPath.read(areaRes.getResponse().getContentAsString(), "$.id");

        var slotRes = mockMvc.perform(post("/slots").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"areaId\":\"%s\",\"slotNumber\":\"H-01\",\"supportsEv\":false,\"supportedCategories\":[\"FOUR_WHEELER\"]}".formatted(areaId)))
                .andExpect(status().isCreated()).andReturn();
        String slotId = JsonPath.read(slotRes.getResponse().getContentAsString(), "$.id");
        UUID sId = UUID.fromString(slotId);
        UUID aId = UUID.fromString(areaId);
        pricingService.create(facilityId, new PricingRuleRequest(aId, VehicleCategory.FOUR_WHEELER, false,
                com.parkassist.pricing.entity.PricingModel.FLAT, new java.math.BigDecimal("30.00"), null,
                com.parkassist.pricing.entity.PaymentTiming.PAY_AT_EXIT, java.util.List.of()));

        VehicleResponse v = createVehicle("MH12HOLD", VehicleCategory.FOUR_WHEELER, false);
        AssignmentResponse assignment = assignmentService.assign(facilityId, adminUserId,
                new AssignParkingRequest(v.id(), aId, sId, aId, sId, RequirementPreference.ANY, null));

        // Slot is now HELD
        assertEquals(ParkingSlotStatus.HELD, slotRepository.findById(sId).orElseThrow().getStatus());

        // Simulate expiry in the future
        expiryService.expireOne(assignment.assignmentId(), Instant.now().plusSeconds(120));

        // Slot status is released back to AVAILABLE
        assertEquals(ParkingSlotStatus.AVAILABLE, slotRepository.findById(sId).orElseThrow().getStatus());
        assertNull(slotRepository.findById(sId).orElseThrow().getHeldUntil());
    }

    @Test
    void adminDashboardSummaryContainsAllMetricsAndUtilization() throws Exception {
        var summaryRes = mockMvc.perform(get("/reports/summary").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configuredCapacity").isNumber())
                .andExpect(jsonPath("$.availableCapacity").isNumber())
                .andExpect(jsonPath("$.heldSlots").isNumber())
                .andExpect(jsonPath("$.occupiedCapacity").isNumber())
                .andExpect(jsonPath("$.blockedSlots").isNumber())
                .andExpect(jsonPath("$.utilizationPercentage").isNumber())
                .andReturn();
    }

    private VehicleResponse createVehicle(String plate, VehicleCategory category, boolean ev) {
        return vehicleService.create(facilityId, new CreateVehicleRequest(category, ev, plate));
    }
}
