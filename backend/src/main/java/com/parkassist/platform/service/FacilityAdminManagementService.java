package com.parkassist.platform.service;

import com.parkassist.audit.repository.AuditLogRepository;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.auth.service.RefreshTokenService;
import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.facility.service.FacilityProvisioningService;
import com.parkassist.platform.dto.PlatformDtos.*;
import com.parkassist.platform.entity.AuditOutcome;
import com.parkassist.platform.entity.FacilityAdminAssignment;
import com.parkassist.platform.entity.PlatformAuditAction;
import com.parkassist.platform.repository.FacilityAdminAssignmentRepository;
import com.parkassist.platform.repository.PlatformAuditLogRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Super Admin management of facility administrator accounts and their facility assignments. Only accounts with the
 * ADMIN role can be managed here: staff and platform administrators are out of scope, so nobody can be promoted.
 */
@Service
public class FacilityAdminManagementService {
    private final UserRepository userRepository;
    private final FacilityRepository facilityRepository;
    private final FacilityAdminAssignmentRepository assignmentRepository;
    private final FacilityProvisioningService provisioningService;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;
    private final PlatformAuditService auditService;
    private final PlatformAuditLogRepository platformAuditRepository;
    private final AuditLogRepository facilityAuditRepository;

    public FacilityAdminManagementService(UserRepository userRepository, FacilityRepository facilityRepository,
                                          FacilityAdminAssignmentRepository assignmentRepository,
                                          FacilityProvisioningService provisioningService, RefreshTokenService refreshTokenService,
                                          PasswordEncoder passwordEncoder, PlatformAuditService auditService,
                                          PlatformAuditLogRepository platformAuditRepository, AuditLogRepository facilityAuditRepository) {
        this.userRepository = userRepository;
        this.facilityRepository = facilityRepository;
        this.assignmentRepository = assignmentRepository;
        this.provisioningService = provisioningService;
        this.refreshTokenService = refreshTokenService;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.platformAuditRepository = platformAuditRepository;
        this.facilityAuditRepository = facilityAuditRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<FacilityAdminSummary> list(String query, UUID facilityId, Boolean active, int page, int size) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<User> admins = userRepository.findAllByRole(UserRole.ADMIN).stream()
                .filter(u -> q.isEmpty() || u.getName().toLowerCase(Locale.ROOT).contains(q) || u.getUsername().toLowerCase(Locale.ROOT).contains(q))
                .filter(u -> active == null || u.isActive() == active)
                .sorted(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        Map<UUID, List<FacilityAdminAssignment>> assignments = admins.isEmpty() ? Map.of()
                : assignmentRepository.findAllByUserIdIn(admins.stream().map(User::getId).toList()).stream()
                .collect(Collectors.groupingBy(a -> a.getUser().getId()));
        List<FacilityAdminSummary> rows = admins.stream()
                .map(u -> summary(u, assignments.getOrDefault(u.getId(), List.of())))
                .filter(s -> facilityId == null || s.facilities().stream().anyMatch(f -> f.id().equals(facilityId)))
                .toList();
        int safeSize = Math.max(1, Math.min(size, 100));
        int from = Math.min(rows.size(), Math.max(0, page) * safeSize);
        return new PageResponse<>(rows.subList(from, Math.min(rows.size(), from + safeSize)), rows.size(), Math.max(0, page), safeSize);
    }

    @Transactional(readOnly = true)
    public FacilityAdminDetail detail(UUID adminId) {
        User admin = admin(adminId);
        List<ActivityItem> activity = new ArrayList<>();
        platformAuditRepository.findTop50ByActorUserIdOrEntityIdOrderByCreatedAtDesc(admin.getId(), admin.getId().toString())
                .forEach(log -> activity.add(new ActivityItem(log.getCreatedAt(), log.getActorUsername(), log.getAction().name(),
                        (log.getFacilityName() == null ? "" : log.getFacilityName() + ": ") + (log.getDetails() == null ? "" : log.getDetails()), "PLATFORM")));
        facilityAuditRepository.findTop30ByActorUserIdOrderByCreatedAtDesc(admin.getId())
                .forEach(log -> activity.add(new ActivityItem(log.getCreatedAt(), admin.getName(), log.getActionType().name(),
                        log.getNotes(), "FACILITY")));
        activity.sort(Comparator.comparing(ActivityItem::at).reversed());
        return new FacilityAdminDetail(summary(admin, assignmentRepository.findAllByUserIdFetched(admin.getId())),
                activity.size() > 50 ? activity.subList(0, 50) : activity);
    }

    @Transactional
    public FacilityAdminDetail create(CreateFacilityAdminRequest request, User actor) {
        List<Facility> facilities = facilities(request.facilityIds());
        provisioningService.assertUsernameAvailable(request.account().username(), true);
        User admin = provisioningService.createFacilityAdmin(facilities.get(0), request.account().name(), request.account().username(),
                passwordEncoder.encode(request.account().password()), actor);
        for (Facility facility : facilities.subList(1, facilities.size())) provisioningService.assign(admin, facility, actor);
        auditService.record(PlatformAuditService.Actor.of(actor), PlatformAuditAction.FACILITY_ADMIN_CREATED, "USER", admin.getId(),
                facilities.get(0), AuditOutcome.SUCCESS, Map.of("username", admin.getUsername(),
                        "facilities", facilities.stream().map(Facility::getName).collect(Collectors.joining(", "))));
        return detail(admin.getId());
    }

    @Transactional
    public FacilityAdminDetail updateAssignments(UUID adminId, UpdateAssignmentsRequest request, User actor) {
        User admin = admin(adminId);
        List<Facility> target = facilities(request.facilityIds());
        Set<UUID> targetIds = target.stream().map(Facility::getId).collect(Collectors.toCollection(LinkedHashSet::new));
        if (request.homeFacilityId() != null && !targetIds.contains(request.homeFacilityId())) {
            throw new BusinessRuleException("INVALID_HOME_FACILITY", "The default facility must be one of the assigned facilities.");
        }
        List<FacilityAdminAssignment> current = assignmentRepository.findAllByUserIdFetched(admin.getId());
        List<String> removed = new ArrayList<>();
        for (FacilityAdminAssignment assignment : current) {
            if (!targetIds.contains(assignment.getFacility().getId())) {
                removed.add(assignment.getFacility().getName());
                assignmentRepository.delete(assignment);
            }
        }
        Set<UUID> currentIds = current.stream().map(a -> a.getFacility().getId()).collect(Collectors.toSet());
        List<String> added = new ArrayList<>();
        for (Facility facility : target) {
            if (!currentIds.contains(facility.getId())) {
                provisioningService.assign(admin, facility, actor);
                added.add(facility.getName());
            }
        }
        UUID home = request.homeFacilityId() != null ? request.homeFacilityId()
                : admin.getFacility() != null && targetIds.contains(admin.getFacility().getId()) ? admin.getFacility().getId()
                : target.get(0).getId();
        if (admin.getFacility() == null || !Objects.equals(admin.getFacility().getId(), home)) {
            admin.setHomeFacility(target.stream().filter(f -> f.getId().equals(home)).findFirst().orElseThrow());
        }
        assignmentRepository.flush();
        if (!removed.isEmpty()) refreshTokenService.revokeAllForUser(admin.getId());
        if (!added.isEmpty() || !removed.isEmpty()) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("username", admin.getUsername());
            details.put("added", added.isEmpty() ? "-" : String.join(", ", added));
            details.put("removed", removed.isEmpty() ? "-" : String.join(", ", removed));
            auditService.record(PlatformAuditService.Actor.of(actor), PlatformAuditAction.FACILITY_ADMIN_ASSIGNMENTS_CHANGED, "USER",
                    admin.getId(), null, AuditOutcome.SUCCESS, details);
        }
        return detail(admin.getId());
    }

    @Transactional
    public FacilityAdminDetail setActive(UUID adminId, boolean active, String reason, User actor) {
        User admin = admin(adminId);
        if (admin.isActive() == active) throw new ConflictException("This administrator is already " + (active ? "active" : "deactivated") + ".");
        admin.setActive(active);
        if (!active) refreshTokenService.revokeAllForUser(admin.getId());
        auditService.record(PlatformAuditService.Actor.of(actor), PlatformAuditAction.FACILITY_ADMIN_STATUS_CHANGED, "USER", admin.getId(),
                admin.getFacility(), AuditOutcome.SUCCESS, Map.of("username", admin.getUsername(), "active", active,
                        "reason", reason == null || reason.isBlank() ? "-" : reason.trim()));
        return detail(admin.getId());
    }

    private FacilityAdminSummary summary(User user, List<FacilityAdminAssignment> assignments) {
        UUID home = user.getFacility() == null ? null : user.getFacility().getId();
        List<AssignedFacility> facilities = assignments.stream()
                .map(a -> new AssignedFacility(a.getFacility().getId(), a.getFacility().getCode(), a.getFacility().getName(),
                        a.getFacility().getStatus(), a.getFacility().getId().equals(home), a.getAssignedAt()))
                .sorted(Comparator.comparing(AssignedFacility::home).reversed().thenComparing(AssignedFacility::name))
                .toList();
        return new FacilityAdminSummary(user.getId(), user.getName(), user.getUsername(), user.isActive(), user.getCreatedAt(),
                user.getLastLoginAt(), user.isMfaEnabled(), facilities);
    }

    private User admin(UUID adminId) {
        User user = userRepository.findByIdWithFacility(adminId).orElseThrow(() -> new ResourceNotFoundException("Administrator not found"));
        if (user.getRole() != UserRole.ADMIN) throw new ResourceNotFoundException("Administrator not found");
        return user;
    }

    private List<Facility> facilities(List<UUID> ids) {
        List<UUID> unique = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (unique.isEmpty()) throw new BusinessRuleException("FACILITY_REQUIRED", "Assign at least one facility.");
        List<Facility> facilities = new ArrayList<>();
        for (UUID id : unique) facilities.add(facilityRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Facility not found")));
        return facilities;
    }
}
