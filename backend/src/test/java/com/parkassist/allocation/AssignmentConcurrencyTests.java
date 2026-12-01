package com.parkassist.allocation;

import com.parkassist.allocation.dto.AssignParkingRequest;
import com.parkassist.allocation.entity.ParkingAssignment;
import com.parkassist.allocation.repository.ParkingAssignmentRepository;
import com.parkassist.allocation.service.AssignmentService;
import com.parkassist.allocation.dto.AssignmentResponse;
import com.parkassist.parking.dto.EntryResponse;
import com.parkassist.parking.service.EntryService;
import com.parkassist.parking.service.ExitService;
import com.parkassist.parking.entity.ParkingSession;
import com.parkassist.parking.entity.ParkingSlotStatus;
import com.parkassist.parking.repository.ParkingSessionRepository;
import com.parkassist.audit.repository.AuditLogRepository;
import com.parkassist.ticket.entity.Ticket;
import com.parkassist.ticket.repository.TicketRepository;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.repository.PaymentRepository;
import com.parkassist.pricing.entity.PaymentTiming;
import com.parkassist.pricing.entity.PricingModel;
import com.parkassist.pricing.entity.PricingRule;
import com.parkassist.pricing.repository.PricingRuleRepository;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.FacilityType;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.parking.entity.ParkingArea;
import com.parkassist.parking.entity.ParkingAreaType;
import com.parkassist.parking.entity.ParkingSlot;
import com.parkassist.parking.entity.Vehicle;
import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingRequirementRepository;
import com.parkassist.parking.repository.ParkingSlotRepository;
import com.parkassist.parking.repository.VehicleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.math.BigDecimal;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@ActiveProfiles("test")
class AssignmentConcurrencyTests {

    @Autowired private AssignmentService assignmentService;
    @Autowired private EntryService entryService;
    @Autowired private ExitService exitService;
    @Autowired private ParkingAssignmentRepository assignmentRepository;
    @Autowired private FacilityRepository facilityRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ParkingAreaRepository areaRepository;
    @Autowired private ParkingSlotRepository slotRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private ParkingRequirementRepository requirementRepository;
    @Autowired private ParkingSessionRepository sessionRepository;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private PricingRuleRepository pricingRuleRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    private UUID facilityId;
    private UUID userId;
    private UUID exitUserId;
    private UUID areaId;
    private UUID slotId;
    private UUID vehicleId;
    private UUID pricingRuleId;
    private final ConcurrentLinkedQueue<UUID> createdAssignmentIds = new ConcurrentLinkedQueue<>();

    @Test
    void simultaneousRequestsForOneSlotOnlyCreateOneHold() throws Exception {
        createFixture();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> attemptAssignment(ready, start));
            var second = executor.submit(() -> attemptAssignment(ready, start));
            ready.await(10, TimeUnit.SECONDS);
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
            assertEquals(1, createdAssignmentIds.size());
        } finally {
            start.countDown();
            executor.shutdownNow();
            cleanupFixture();
        }
    }

    @Test
    void heldSlotCreatesTicketAndActiveSession() {
        createFixture();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            AssignmentResponse assignment = assignmentService.assign(facilityId, userId,
                    new AssignParkingRequest(vehicleId, areaId, slotId, areaId, slotId,
                            com.parkassist.parking.entity.RequirementPreference.ANY, null));
            createdAssignmentIds.add(assignment.assignmentId());
            EntryResponse entry = entryService.createSession(facilityId, userId, assignment.assignmentId());

            assertEquals("ACTIVE", entry.status().name());
            assertEquals(true, entry.ticket().ticketNumber().startsWith("PA-"));
            assertEquals(ParkingSlotStatus.OCCUPIED, slotRepository.findById(slotId).orElseThrow().getStatus());
            assertEquals(com.parkassist.allocation.entity.AssignmentStatus.CONSUMED,
                    assignmentRepository.findById(assignment.assignmentId()).orElseThrow().getStatus());
        });
    }

    @Test
    void payAtExitCompletesSessionAndReleasesSlot() {
        createFixture();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            AssignmentResponse assignment = assignmentService.assign(facilityId, userId,
                    new AssignParkingRequest(vehicleId, areaId, slotId, areaId, slotId,
                            com.parkassist.parking.entity.RequirementPreference.ANY, null));
            createdAssignmentIds.add(assignment.assignmentId());
            EntryResponse entry = entryService.createSession(facilityId, userId, assignment.assignmentId());

            var exit = exitService.complete(facilityId, exitUserId, entry.sessionId(), null, PaymentMethod.CASH);

            assertEquals("COMPLETED", exit.status().name());
            assertEquals(new BigDecimal("50.00"), exit.amountPaid());
            assertEquals(ParkingSlotStatus.AVAILABLE, slotRepository.findById(slotId).orElseThrow().getStatus());
            assertEquals(1, paymentRepository.findAllBySessionIdAndSessionFacilityId(entry.sessionId(), facilityId).size());
        });
    }

    private UUID attemptAssignment(CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        start.await();
        try {
            UUID assignmentId = new TransactionTemplate(transactionManager).execute(status -> assignmentService.assign(
                    facilityId, userId, new AssignParkingRequest(vehicleId, areaId, slotId, areaId, slotId,
                            com.parkassist.parking.entity.RequirementPreference.ANY, null)).assignmentId());
            createdAssignmentIds.add(assignmentId);
            return assignmentId;
        } catch (RuntimeException conflict) {
            return null;
        }
    }

    private void createFixture() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Facility facility = facilityRepository.saveAndFlush(new Facility("Concurrency Test", FacilityType.PRIVATE, null, 60));
            facilityId = facility.getId();
            User user = userRepository.saveAndFlush(new User(facility, "entry-" + UUID.randomUUID(), "encoded", UserRole.STAFF_ENTRY, "Entry", null));
            userId = user.getId();
            exitUserId = userRepository.saveAndFlush(new User(facility, "exit-" + UUID.randomUUID(), "encoded", UserRole.STAFF_EXIT, "Exit", null)).getId();
            ParkingArea area = new ParkingArea(facility, "Test Area", ParkingAreaType.SLOT_BASED, null);
            area.setSupportedCategories(java.util.Set.of(VehicleCategory.FOUR_WHEELER));
            areaId = areaRepository.saveAndFlush(area).getId();
            ParkingSlot slot = new ParkingSlot(area, "TEST-1");
            slot.setSupportedCategories(java.util.Set.of(VehicleCategory.FOUR_WHEELER));
            slotId = slotRepository.saveAndFlush(slot).getId();
            vehicleId = vehicleRepository.saveAndFlush(new Vehicle(facility, VehicleCategory.FOUR_WHEELER, false, null)).getId();
            // Tickets are only issued where a pricing rule applies, so every fixture needs one.
            pricingRuleId = pricingRuleRepository.saveAndFlush(new PricingRule(facility, null,
                    VehicleCategory.FOUR_WHEELER, false, PricingModel.FLAT, new BigDecimal("50.00"),
                    null, PaymentTiming.PAY_AT_EXIT)).getId();
        });
    }

    @AfterEach
    void cleanupFixture() {
        if (facilityId == null) return;
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (UUID assignmentId : createdAssignmentIds) {
                ParkingAssignment assignment = assignmentRepository.findById(assignmentId).orElse(null);
                if (assignment != null) {
                    UUID requirementId = assignment.getRequirement().getId();
                    ParkingSession session = assignment.getRequirement().getSession();
                    if (session != null) {
                        auditLogRepository.deleteAll(auditLogRepository.findAllByFacilityIdOrderByCreatedAtDesc(facilityId));
                        paymentRepository.deleteAll(paymentRepository.findAllBySessionIdAndSessionFacilityId(session.getId(), facilityId));
                        UUID ticketId = session.getTicket().getId();
                        assignmentRepository.delete(assignment);
                        requirementRepository.deleteById(requirementId);
                        sessionRepository.delete(session);
                        ticketRepository.deleteById(ticketId);
                    } else {
                        assignmentRepository.delete(assignment);
                        requirementRepository.deleteById(requirementId);
                    }
                }
            }
            slotRepository.deleteById(slotId);
            if (pricingRuleId != null) pricingRuleRepository.deleteById(pricingRuleId);
            areaRepository.deleteById(areaId);
            vehicleRepository.deleteById(vehicleId);
            userRepository.deleteById(userId);
            userRepository.deleteById(exitUserId);
            facilityRepository.deleteById(facilityId);
        });
    }
}
