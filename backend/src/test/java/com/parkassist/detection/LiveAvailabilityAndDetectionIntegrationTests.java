package com.parkassist.detection;

import com.jayway.jsonpath.JsonPath;
import com.parkassist.auth.dto.LoginRequest;
import com.parkassist.auth.dto.RegisterFacilityAdminRequest;
import com.parkassist.auth.service.AuthenticationService;
import com.parkassist.auth.service.InvitationService;
import com.parkassist.auth.service.OnboardingService;
import com.parkassist.detection.dto.DetectVehicleRequest;
import com.parkassist.detection.entity.GateType;
import com.parkassist.detection.entity.SensorType;
import com.parkassist.detection.service.DetectionService;
import com.parkassist.facility.entity.FacilityType;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.parking.dto.ParkingAreaRequest;
import com.parkassist.parking.dto.ParkingSlotRequest;
import com.parkassist.parking.entity.ParkingAreaType;
import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.parking.service.EntryService;
import com.parkassist.parking.service.ExitService;
import com.parkassist.parking.service.ParkingAreaService;
import com.parkassist.parking.service.ParkingSlotService;
import com.parkassist.parking.service.VehicleService;
import com.parkassist.pricing.dto.PricingRuleRequest;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.pricing.entity.PricingModel;
import com.parkassist.pricing.service.PricingService;
import com.parkassist.realtime.handler.LiveAvailabilityWebSocketHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class LiveAvailabilityAndDetectionIntegrationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OnboardingService onboardingService;
    @Autowired private AuthenticationService authenticationService;
    @Autowired private InvitationService invitationService;
    @Autowired private FacilityRepository facilityRepository;
    @Autowired private ParkingAreaService areaService;
    @Autowired private ParkingSlotService slotService;
    @Autowired private VehicleService vehicleService;
    @Autowired private PricingService pricingService;
    @Autowired private DetectionService detectionService;
    @Autowired private LiveAvailabilityWebSocketHandler webSocketHandler;

    private UUID facilityId;
    private UUID adminUserId;
    private String adminUsername;
    private String adminToken;
    private String entryToken;
    private String exitToken;

    @BeforeEach
    void setUp() throws Exception {
        String username = "admin-live-" + UUID.randomUUID();
        adminUsername = username;
        String invite = facilityRepository.count() > 0
                ? invitationService.createInvitation(new com.parkassist.auth.dto.CreateInvitationRequest(null, com.parkassist.auth.entity.UserRole.ADMIN, 72), "system").code()
                : null;

        var registered = onboardingService.registerFacilityAndAdmin(new RegisterFacilityAdminRequest(
                "Live Security Facility", FacilityType.COMMERCIAL, "Gate 1 Sensor Blvd", 120,
                "Security Admin", username, "TestPassword@123", "TestPassword@123", invite));
        facilityId = registered.facilityId();
        adminUserId = registered.adminUserId();
        adminToken = authenticationService.login(new LoginRequest(username, "TestPassword@123")).token();

        String entryUser = "entry-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Entry Staff\",\"username\":\"" + entryUser + "\",\"password\":\"TestPassword@123\",\"role\":\"STAFF_ENTRY\"}"))
                .andExpect(status().isCreated());
        entryToken = authenticationService.login(new LoginRequest(entryUser, "TestPassword@123")).token();

        String exitUser = "exit-" + UUID.randomUUID();
        mockMvc.perform(post("/staff").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Exit Staff\",\"username\":\"" + exitUser + "\",\"password\":\"TestPassword@123\",\"role\":\"STAFF_EXIT\"}"))
                .andExpect(status().isCreated());
        exitToken = authenticationService.login(new LoginRequest(exitUser, "TestPassword@123")).token();
    }

    @Test
    void testLiveAvailabilityEndpointReturnsSummaryAndAreaBreakdown() throws Exception {
        // Create an area with slots
        var area = areaService.create(facilityId, new ParkingAreaRequest(
                "Level 1 Security Deck", ParkingAreaType.SLOT_BASED, null, false, Set.of(VehicleCategory.FOUR_WHEELER), Set.of(), null
        ));
        slotService.create(facilityId, new ParkingSlotRequest(area.id(), "A-01", false, Set.of(VehicleCategory.FOUR_WHEELER), Set.of()));
        slotService.create(facilityId, new ParkingSlotRequest(area.id(), "A-02", false, Set.of(VehicleCategory.FOUR_WHEELER), Set.of()));

        // Authenticated availability endpoint
        mockMvc.perform(get("/availability").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.facilitySummary.configuredCapacity", is(2)))
                .andExpect(jsonPath("$.facilitySummary.availableCapacity", is(2)))
                .andExpect(jsonPath("$.facilitySummary.occupiedCapacity", is(0)))
                .andExpect(jsonPath("$.areas", hasSize(1)))
                .andExpect(jsonPath("$.areas[0].name", is("Level 1 Security Deck")))
                .andExpect(jsonPath("$.areas[0].totalSpaces", is(2)))
                .andExpect(jsonPath("$.areas[0].availableCapacity", is(2)))
                .andExpect(jsonPath("$.timestamp", notNullValue()));

        // Public availability endpoint (accessible without authentication for LED boards)
        mockMvc.perform(get("/availability/public/" + facilityId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.facilitySummary.configuredCapacity", is(2)))
                .andExpect(jsonPath("$.facilitySummary.availableCapacity", is(2)));
    }

    @Test
    void testPhysicalVehicleDetectionAtEntryGate() throws Exception {
        DetectVehicleRequest req = new DetectVehicleRequest(
                "CAM-ENTRY-01", SensorType.CAMERA, GateType.ENTRY, "KA-05-MJ-9999", 0.98
        );

        mockMvc.perform(post("/detection/events").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sensorId", is("CAM-ENTRY-01")))
                .andExpect(jsonPath("$.gateType", is("ENTRY")))
                .andExpect(jsonPath("$.licensePlate", is("KA-05-MJ-9999")))
                .andExpect(jsonPath("$.status", is("VERIFIED")))
                .andExpect(jsonPath("$.notes", containsString("Physical detection verified")));

        // Check recent detection logs
        mockMvc.perform(get("/detection/events").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$[0].licensePlate", is("KA-05-MJ-9999")));
    }

    @Test
    void testPhysicalVehicleDetectionAtExitWithoutCheckoutTriggersCriticalAlert() throws Exception {
        // 1. Setup slot and entry session for a vehicle
        var area = areaService.create(facilityId, new ParkingAreaRequest(
                "Main Deck", ParkingAreaType.SLOT_BASED, null, false, Set.of(VehicleCategory.FOUR_WHEELER), Set.of(), null
        ));
        var slot = slotService.create(facilityId, new ParkingSlotRequest(area.id(), "M-01", false, Set.of(VehicleCategory.FOUR_WHEELER), Set.of()));

        pricingService.create(facilityId, new PricingRuleRequest(
                area.id(), VehicleCategory.FOUR_WHEELER, false, PricingModel.FLAT,
                BigDecimal.valueOf(50), null, PaymentTiming.PAY_AT_EXIT, List.of()
        ));

        // Create vehicle and entry session
        String plate = "DL-01-AB-1234";
        var vehicle = vehicleService.create(facilityId, new com.parkassist.parking.dto.CreateVehicleRequest(
                VehicleCategory.FOUR_WHEELER, false, plate
        ));

        // Allocate and enter
        String assignPayload = """
                {"vehicleId":"%s","areaId":"%s","slotId":"%s","preference":"ANY","requestedFeatureId":null}
                """.formatted(vehicle.id(), area.id(), slot.id());
        var assignRes = mockMvc.perform(post("/parking/assign").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON).content(assignPayload))
                .andExpect(status().isCreated()).andReturn();
        String assignmentId = JsonPath.read(assignRes.getResponse().getContentAsString(), "$.assignmentId");

        mockMvc.perform(post("/sessions").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assignmentId\":\"" + assignmentId + "\"}"))
                .andExpect(status().isCreated());

        // 2. Camera detects this vehicle at EXIT GATE without checkout!
        DetectVehicleRequest exitCameraDetect = new DetectVehicleRequest(
                "CAM-EXIT-01", SensorType.CAMERA, GateType.EXIT, plate, 0.99
        );

        mockMvc.perform(post("/detection/events").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(exitCameraDetect)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("UNAUTHORIZED_EXIT")))
                .andExpect(jsonPath("$.notes", containsString("without checkout")));

        // 3. Verify security alert was generated
        var alertsRes = mockMvc.perform(get("/detection/alerts?unacknowledgedOnly=true").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].alertType", is("UNAUTHORIZED_EXIT")))
                .andExpect(jsonPath("$[0].licensePlate", is(plate)))
                .andExpect(jsonPath("$[0].severity", is("HIGH")))
                .andExpect(jsonPath("$[0].resolved", is(false)))
                .andReturn();

        String alertId = JsonPath.read(alertsRes.getResponse().getContentAsString(), "$[0].id");

        // 4. Staff acknowledges / resolves the alert
        mockMvc.perform(post("/detection/alerts/" + alertId + "/resolve").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolved", is(true)))
                .andExpect(jsonPath("$.resolvedBy", is(adminUsername)));

        // 5. Unacknowledged alerts list is now empty
        mockMvc.perform(get("/detection/alerts?unacknowledgedOnly=true").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void testAuthorizedExitAfterCheckoutDoesNotTriggerAlert() throws Exception {
        var area = areaService.create(facilityId, new ParkingAreaRequest(
                "Exit Deck", ParkingAreaType.SLOT_BASED, null, false, Set.of(VehicleCategory.FOUR_WHEELER), Set.of(), null
        ));
        var slot = slotService.create(facilityId, new ParkingSlotRequest(area.id(), "E-01", false, Set.of(VehicleCategory.FOUR_WHEELER), Set.of()));

        pricingService.create(facilityId, new PricingRuleRequest(
                area.id(), VehicleCategory.FOUR_WHEELER, false, PricingModel.FLAT,
                BigDecimal.valueOf(40), null, PaymentTiming.PAY_AT_EXIT, List.of()
        ));

        String plate = "MH-12-PQ-5555";
        var vehicle = vehicleService.create(facilityId, new com.parkassist.parking.dto.CreateVehicleRequest(
                VehicleCategory.FOUR_WHEELER, false, plate
        ));

        String assignPayload = """
                {"vehicleId":"%s","areaId":"%s","slotId":"%s","preference":"ANY","requestedFeatureId":null}
                """.formatted(vehicle.id(), area.id(), slot.id());
        var assignRes = mockMvc.perform(post("/parking/assign").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON).content(assignPayload))
                .andExpect(status().isCreated()).andReturn();
        String assignmentId = JsonPath.read(assignRes.getResponse().getContentAsString(), "$.assignmentId");

        var sessionRes = mockMvc.perform(post("/sessions").header("Authorization", "Bearer " + entryToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assignmentId\":\"" + assignmentId + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        String sessionId = JsonPath.read(sessionRes.getResponse().getContentAsString(), "$.sessionId");

        // Complete legitimate checkout
        mockMvc.perform(post("/sessions/" + sessionId + "/exit").header("Authorization", "Bearer " + exitToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("COMPLETED")));

        // Now vehicle exits past the camera
        DetectVehicleRequest exitCameraDetect = new DetectVehicleRequest(
                "CAM-EXIT-01", SensorType.CAMERA, GateType.EXIT, plate, 0.99
        );

        mockMvc.perform(post("/detection/events").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(exitCameraDetect)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("VERIFIED")))
                .andExpect(jsonPath("$.notes", containsString("Authorized exit")));

        // Verify NO alerts triggered
        mockMvc.perform(get("/detection/alerts?unacknowledgedOnly=true").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }
}
