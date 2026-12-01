package com.parkassist.platform.service;

import com.parkassist.audit.repository.AuditLogRepository;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.dto.FacilityDetails;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.FacilityStatus;
import com.parkassist.facility.entity.FacilityType;
import com.parkassist.facility.entity.RegistrationSource;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.facility.service.FacilityProvisioningService;
import com.parkassist.parking.repository.ParkingSessionRepository;
import com.parkassist.parking.service.ParkingAreaService;
import com.parkassist.payment.entity.Payment;
import com.parkassist.payment.entity.PaymentStatus;
import com.parkassist.payment.repository.PaymentRepository;
import com.parkassist.payment.service.PaymentSettingsService;
import com.parkassist.platform.dto.PlatformDtos.*;
import com.parkassist.platform.entity.AuditOutcome;
import com.parkassist.platform.entity.FacilityAdminAssignment;
import com.parkassist.platform.entity.FacilityRegistrationRequest;
import com.parkassist.platform.entity.PlatformAuditAction;
import com.parkassist.platform.repository.FacilityAdminAssignmentRepository;
import com.parkassist.platform.repository.FacilityRegistrationRequestRepository;
import com.parkassist.platform.repository.PlatformAuditLogRepository;
import com.parkassist.pricing.repository.PricingRuleRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Platform-wide facility management for Super Admins. Detail views are read-only. */
@Service
public class PlatformFacilityService {
    private final FacilityRepository facilityRepository;
    private final FacilityProvisioningService provisioningService;
    private final FacilityAdminAssignmentRepository assignmentRepository;
    private final FacilityRegistrationRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final PlatformStatsQueries stats;
    private final ParkingAreaService areaService;
    private final PricingRuleRepository pricingRuleRepository;
    private final PaymentSettingsService paymentSettingsService;
    private final ParkingSessionRepository sessionRepository;
    private final PaymentRepository paymentRepository;
    private final AuditLogRepository facilityAuditRepository;
    private final PlatformAuditLogRepository platformAuditRepository;
    private final PlatformAuditService auditService;
    private final PasswordEncoder passwordEncoder;

    public PlatformFacilityService(FacilityRepository facilityRepository, FacilityProvisioningService provisioningService,
                                   FacilityAdminAssignmentRepository assignmentRepository,
                                   FacilityRegistrationRequestRepository requestRepository, UserRepository userRepository,
                                   PlatformStatsQueries stats, ParkingAreaService areaService, PricingRuleRepository pricingRuleRepository,
                                   PaymentSettingsService paymentSettingsService, ParkingSessionRepository sessionRepository,
                                   PaymentRepository paymentRepository, AuditLogRepository facilityAuditRepository,
                                   PlatformAuditLogRepository platformAuditRepository, PlatformAuditService auditService,
                                   PasswordEncoder passwordEncoder) {
        this.facilityRepository = facilityRepository;
        this.provisioningService = provisioningService;
        this.assignmentRepository = assignmentRepository;
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
        this.stats = stats;
        this.areaService = areaService;
        this.pricingRuleRepository = pricingRuleRepository;
        this.paymentSettingsService = paymentSettingsService;
        this.sessionRepository = sessionRepository;
        this.paymentRepository = paymentRepository;
        this.facilityAuditRepository = facilityAuditRepository;
        this.platformAuditRepository = platformAuditRepository;
        this.auditService = auditService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public PageResponse<FacilitySummary> list(String query, FacilityType type, String city, String state, FacilityStatus status,
                                              String sort, int page, int size) {
        Specification<Facility> spec = (root, criteria, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (query != null && !query.isBlank()) {
                String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(cb.like(cb.lower(root.get("name")), like), cb.like(cb.lower(root.get("code")), like)));
            }
            if (type != null) predicates.add(cb.equal(root.get("facilityType"), type));
            if (city != null && !city.isBlank()) predicates.add(cb.equal(cb.lower(root.get("city")), city.trim().toLowerCase(Locale.ROOT)));
            if (state != null && !state.isBlank()) predicates.add(cb.equal(cb.lower(root.get("state")), state.trim().toLowerCase(Locale.ROOT)));
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Sort order = switch (sort == null ? "" : sort) {
            case "name" -> Sort.by("name").ascending();
            case "oldest" -> Sort.by("createdAt").ascending();
            default -> Sort.by("createdAt").descending();
        };
        Page<Facility> result = facilityRepository.findAll(spec, PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)), order));
        return new PageResponse<>(summaries(result.getContent()), result.getTotalElements(), result.getNumber(), result.getSize());
    }

    @Transactional(readOnly = true)
    public FacilityFilterOptions filterOptions() {
        return new FacilityFilterOptions(facilityRepository.distinctCities(), facilityRepository.distinctStates());
    }

    @Transactional(readOnly = true)
    public FacilityDetail detail(UUID facilityId) {
        Facility facility = find(facilityId);
        FacilitySummary summary = summaries(List.of(facility)).get(0);
        List<AreaSummary> areas = areaService.list(facilityId).stream()
                .map(a -> new AreaSummary(a.id(), a.name(), a.areaType().name(), a.status().name(), a.totalSpaces(), a.occupiedSpaces(),
                        a.heldSpaces(), a.blockedSpaces(), a.supportsEv(), new ArrayList<>(a.features())))
                .toList();
        List<StaffSummary> staff = userRepository.findAllByFacilityId(facilityId).stream()
                .filter(u -> u.getRole() == UserRole.STAFF_ENTRY || u.getRole() == UserRole.STAFF_EXIT)
                .map(u -> new StaffSummary(u.getId(), u.getName(), u.getUsername(), u.getRole(), u.getShiftZone(), u.isActive(), u.getLastLoginAt()))
                .toList();
        List<PricingSummary> pricing = pricingRuleRepository.findAllByFacilityId(facilityId).stream()
                .map(r -> new PricingSummary(r.getId(), r.getArea() == null ? "All areas" : r.getArea().getName(), r.getVehicleCategory().name(),
                        r.isElectricVehicle(), r.getPricingModel().name(), r.getBaseRate(), r.getHourlyRate(), r.getPaymentTiming().name(), r.isActive()))
                .toList();
        // Bank details are masked: the platform view never needs the full account number.
        List<PaymentMethodSummary> methods = paymentSettingsService.list(facilityId).stream()
                .map(m -> new PaymentMethodSummary(m.method().name(), m.displayLabel(), m.enabled(), m.accountHolderName(), m.bankName(),
                        m.accountNumberMasked(), m.ifscCode(), m.upiId()))
                .toList();
        Instant now = Instant.now();
        List<Payment> recentPayments = paymentRepository.findAllByFacilityIdAndPaymentTimeBetween(facilityId, now.minus(Duration.ofDays(30)), now);
        Map<String, BigDecimal> byMethod = new LinkedHashMap<>();
        long completed = 0;
        for (Payment payment : recentPayments) {
            if (payment.getPaymentStatus() == PaymentStatus.COMPLETED) {
                byMethod.merge(payment.getPaymentMethod().name(), payment.getAmount(), BigDecimal::add);
                completed++;
            } else if (payment.getPaymentStatus() == PaymentStatus.REFUNDED) {
                byMethod.merge(payment.getPaymentMethod().name(), payment.getAmount().negate(), BigDecimal::add);
            }
        }
        List<Payment> pending = paymentRepository.findAllByFacilityIdAndStatus(facilityId, PaymentStatus.PENDING);
        PaymentTotals totals = new PaymentTotals(
                money(stats.revenue(List.of(facilityId), now.minus(Duration.ofDays(30)), now).getOrDefault(facilityId, BigDecimal.ZERO)),
                money(stats.revenue(List.of(facilityId), null, null).getOrDefault(facilityId, BigDecimal.ZERO)),
                completed, byMethod,
                money(pending.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)), pending.size());
        List<SessionSummary> sessions = sessionRepository.findRecentByFacilityId(facilityId).stream()
                .map(s -> new SessionSummary(s.getId(), s.getTicket().getTicketNumber(), s.getVehicle().getLicensePlate(),
                        s.getVehicle().getCategory().name(), s.getSlot() == null ? s.getArea().getName() : s.getArea().getName() + " · " + s.getSlot().getSlotNumber(),
                        s.getEntryTime(), s.getExitTime(), s.getStatus().name(), s.getFinalCharge()))
                .toList();
        List<ActivityItem> activity = new ArrayList<>();
        facilityAuditRepository.findTop30ByFacilityIdOrderByCreatedAtDesc(facilityId).forEach(log -> activity.add(new ActivityItem(
                log.getCreatedAt(), log.getActorUser() == null ? "System" : log.getActorUser().getName(),
                log.getActionType().name(), log.getNotes(), "FACILITY")));
        platformAuditRepository.findTop50ByFacilityIdOrderByCreatedAtDesc(facilityId).forEach(log -> activity.add(new ActivityItem(
                log.getCreatedAt(), log.getActorUsername(), log.getAction().name(), log.getDetails(), "PLATFORM")));
        activity.sort(Comparator.comparing(ActivityItem::at).reversed());
        List<RegistrationHistoryItem> history = requestRepository.findAllByFacilityIdOrderBySubmittedAtDesc(facilityId).stream()
                .map(r -> new RegistrationHistoryItem(r.getId(), r.getStatus(), r.getSource(), r.getSubmittedAt(), r.getReviewedAt(),
                        r.getReviewedBy() == null ? null : r.getReviewedBy().getName(), r.getReviewNote()))
                .toList();
        return new FacilityDetail(summary, facility.getAddress(), facility.getPostalCode(), facility.getContactPhone(),
                facility.getContactEmail(), facility.getDeclaredCapacity(), facility.getFloorCount(), facility.getOperatingHours(),
                facility.getDescription(), facility.getHoldTimeoutSeconds(), facility.getStatusReason(), facility.getStatusChangedAt(),
                facility.getUpdatedAt(), areas, summary.admins(), staff, pricing, methods, totals, sessions,
                activity.size() > 60 ? activity.subList(0, 60) : activity, history);
    }

    /** Registers an active facility on the Super Admin's authority, with a new and/or existing administrators. */
    @Transactional
    public FacilityDetail register(RegisterFacilityRequest request, User actor) {
        List<UUID> existing = request.existingAdminIds() == null ? List.of() : request.existingAdminIds().stream().distinct().toList();
        if (request.newAdmin() == null && existing.isEmpty()) {
            throw new BusinessRuleException("ADMIN_REQUIRED", "Create a new administrator or assign at least one existing administrator.");
        }
        FacilityDetails details = request.facility();
        provisioningService.assertNotDuplicate(details.name(), details.city(), null, null);
        List<User> existingAdmins = new ArrayList<>();
        for (UUID adminId : existing) {
            User admin = userRepository.findById(adminId).orElseThrow(() -> new ResourceNotFoundException("Administrator not found"));
            if (admin.getRole() != UserRole.ADMIN) throw new BusinessRuleException("INVALID_ADMIN", admin.getUsername() + " is not a facility administrator.");
            existingAdmins.add(admin);
        }
        if (request.newAdmin() != null) provisioningService.assertUsernameAvailable(request.newAdmin().username(), true);
        Facility facility = provisioningService.createFacility(details, RegistrationSource.SUPER_ADMIN);
        List<String> adminNames = new ArrayList<>();
        User primary = null;
        if (request.newAdmin() != null) {
            primary = provisioningService.createFacilityAdmin(facility, request.newAdmin().name(), request.newAdmin().username(),
                    passwordEncoder.encode(request.newAdmin().password()), actor);
            adminNames.add(primary.getUsername());
            auditService.record(PlatformAuditService.Actor.of(actor), PlatformAuditAction.FACILITY_ADMIN_CREATED, "USER",
                    primary.getId(), facility, AuditOutcome.SUCCESS, Map.of("username", primary.getUsername()));
        }
        for (User admin : existingAdmins) {
            provisioningService.assign(admin, facility, actor);
            adminNames.add(admin.getUsername());
            if (primary == null) primary = admin;
        }
        FacilityRegistrationRequest record = new FacilityRegistrationRequest(RegistrationSource.SUPER_ADMIN, facility.getName(),
                facility.getFacilityType(), facility.getAddress() == null ? "-" : facility.getAddress(), facility.getHoldTimeoutSeconds(),
                primary.getName(), primary.getUsername(), null);
        record.details(facility.getCity(), facility.getState(), facility.getPostalCode(), facility.getContactPhone(), facility.getContactEmail(),
                facility.getDeclaredCapacity(), facility.getFloorCount(), facility.getOperatingHours(), facility.getDescription());
        record.approve(actor, "Registered by platform administrator", facility, primary);
        requestRepository.save(record);
        auditService.record(PlatformAuditService.Actor.of(actor), PlatformAuditAction.FACILITY_REGISTERED, "FACILITY", facility.getId(),
                facility, AuditOutcome.SUCCESS, Map.of("facilityRef", facility.getCode(), "admins", String.join(", ", adminNames)));
        return detail(facility.getId());
    }

    @Transactional
    public FacilityDetail update(UUID facilityId, FacilityDetails details, User actor) {
        Facility facility = find(facilityId);
        provisioningService.assertNotDuplicate(details.name(), details.city(), facilityId, UUID.randomUUID());
        Map<String, Object> before = snapshot(facility);
        provisioningService.apply(facility, details);
        Map<String, Object> after = snapshot(facility);
        Set<String> changed = new HashSet<>();
        after.forEach((key, value) -> {
            if (!java.util.Objects.equals(before.get(key), value)) changed.add(key);
        });
        facilityRepository.saveAndFlush(facility);
        auditService.record(PlatformAuditService.Actor.of(actor), PlatformAuditAction.FACILITY_UPDATED, "FACILITY", facility.getId(),
                facility, AuditOutcome.SUCCESS, Map.of("changedFields", changed.isEmpty() ? "none" : String.join(", ", new java.util.TreeSet<>(changed))));
        return detail(facilityId);
    }

    @Transactional
    public FacilitySummary changeStatus(UUID facilityId, FacilityStatus status, String reason, User actor) {
        Facility facility = find(facilityId);
        FacilityStatus previous = facility.getStatus();
        if (previous == status) throw new ConflictException("The facility is already " + status.name().toLowerCase(Locale.ROOT) + ".");
        String cleanReason = reason == null || reason.isBlank() ? null : reason.trim();
        if (status != FacilityStatus.ACTIVE && (cleanReason == null || cleanReason.length() < 5)) {
            throw new BusinessRuleException("REASON_REQUIRED", "Give a reason (at least 5 characters) for suspending or deactivating a facility.");
        }
        facility.changeStatus(status, cleanReason);
        facilityRepository.saveAndFlush(facility);
        auditService.record(PlatformAuditService.Actor.of(actor), PlatformAuditAction.FACILITY_STATUS_CHANGED, "FACILITY", facility.getId(),
                facility, AuditOutcome.SUCCESS, Map.of("from", previous, "to", status, "reason", cleanReason == null ? "-" : cleanReason));
        return summaries(List.of(facility)).get(0);
    }

    @Transactional(readOnly = true)
    public List<FacilitySummary> summaries(List<Facility> facilities) {
        if (facilities.isEmpty()) return List.of();
        List<UUID> ids = facilities.stream().map(Facility::getId).toList();
        Map<UUID, PlatformStatsQueries.Occupancy> occupancy = stats.occupancy(ids);
        Map<UUID, Long> active = stats.activeSessions(ids);
        Map<UUID, List<AdminRef>> admins = assignmentRepository.findAllByFacilityIdIn(ids).stream()
                .collect(Collectors.groupingBy(a -> a.getFacility().getId(), LinkedHashMap::new,
                        Collectors.mapping(this::adminRef, Collectors.toList())));
        return facilities.stream().map(f -> {
            PlatformStatsQueries.Occupancy o = occupancy.getOrDefault(f.getId(), new PlatformStatsQueries.Occupancy(0, 0, 0, 0, 0));
            double pct = o.capacity() == 0 ? 0 : Math.round(o.occupied() * 1000.0 / o.capacity()) / 10.0;
            return new FacilitySummary(f.getId(), f.getCode(), f.getName(), f.getFacilityType(), f.getCity(), f.getState(), f.getStatus(),
                    f.getRegistrationSource(), f.getCreatedAt(), admins.getOrDefault(f.getId(), List.of()), o.capacity(), o.occupied(),
                    o.available(), pct, active.getOrDefault(f.getId(), 0L));
        }).toList();
    }

    private AdminRef adminRef(FacilityAdminAssignment assignment) {
        User user = assignment.getUser();
        return new AdminRef(user.getId(), user.getName(), user.getUsername(), user.isActive());
    }

    private Facility find(UUID facilityId) {
        return facilityRepository.findById(facilityId).orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
    }

    private static Map<String, Object> snapshot(Facility f) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", f.getName());
        map.put("type", f.getFacilityType());
        map.put("address", f.getAddress());
        map.put("city", f.getCity());
        map.put("state", f.getState());
        map.put("postalCode", f.getPostalCode());
        map.put("contactPhone", f.getContactPhone());
        map.put("contactEmail", f.getContactEmail());
        map.put("totalCapacity", f.getDeclaredCapacity());
        map.put("floors", f.getFloorCount());
        map.put("operatingHours", f.getOperatingHours());
        map.put("description", f.getDescription());
        map.put("holdTimeout", f.getHoldTimeoutSeconds());
        return map;
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }
}
