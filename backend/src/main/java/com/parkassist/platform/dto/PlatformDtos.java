package com.parkassist.platform.dto;

import com.parkassist.auth.entity.UserRole;
import com.parkassist.facility.dto.FacilityDetails;
import com.parkassist.facility.entity.FacilityStatus;
import com.parkassist.facility.entity.FacilityType;
import com.parkassist.facility.entity.RegistrationSource;
import com.parkassist.platform.entity.AuditOutcome;
import com.parkassist.platform.entity.PlatformAuditAction;
import com.parkassist.platform.entity.RegistrationStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Request and response shapes of the Super Admin API. */
public final class PlatformDtos {
    private PlatformDtos() {
    }

    public record PageResponse<T>(List<T> items, long total, int page, int size) {
    }

    // ---- Facilities -------------------------------------------------------------------------------------------

    public record AdminRef(UUID id, String name, String username, boolean active) {
    }

    public record FacilitySummary(UUID id, String code, String name, FacilityType facilityType, String city, String state,
                                  FacilityStatus status, RegistrationSource registrationSource, Instant createdAt,
                                  List<AdminRef> admins, int capacity, int occupied, int available, double occupancyPercent,
                                  long activeSessions) {
    }

    public record FacilityFilterOptions(List<String> cities, List<String> states) {
    }

    /** New administrator account to create, with the facility as its home. */
    public record NewAdminAccount(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(min = 3, max = 100)
            @Pattern(regexp = "[A-Za-z0-9._-]+", message = "Username may contain letters, digits, dots, hyphens and underscores") String username,
            @NotBlank @Size(min = 8, max = 100)
            @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).*$", message = "Password must contain at least one letter and one number") String password) {
    }

    /** Super Admin registration of a facility: create a new administrator and/or assign existing ones. */
    public record RegisterFacilityRequest(
            @NotNull @Valid FacilityDetails facility,
            @Valid NewAdminAccount newAdmin,
            List<UUID> existingAdminIds) {
    }

    public record ChangeFacilityStatusRequest(@NotNull FacilityStatus status, @Size(max = 500) String reason) {
    }

    public record AreaSummary(UUID id, String name, String areaType, String status, int capacity, int occupied, int held, int blocked,
                              boolean supportsEv, List<String> vehicleCategories) {
    }

    public record StaffSummary(UUID id, String name, String username, UserRole role, String shiftZone, boolean active, Instant lastLoginAt) {
    }

    public record PricingSummary(UUID id, String area, String vehicleCategory, boolean electric, String model, BigDecimal baseRate,
                                 BigDecimal hourlyRate, String paymentTiming, boolean active) {
    }

    public record PaymentMethodSummary(String method, String label, boolean enabled, String accountHolderName, String bankName,
                                       String accountNumberMasked, String ifscCode, String upiId) {
    }

    public record SessionSummary(UUID id, String ticketNumber, String licensePlate, String vehicleCategory, String location,
                                 Instant entryTime, Instant exitTime, String status, BigDecimal charge) {
    }

    public record PaymentTotals(BigDecimal netRevenue30d, BigDecimal netRevenueAllTime, long payments30d,
                                Map<String, BigDecimal> byMethod30d, BigDecimal pendingVerification, long pendingCount) {
    }

    public record ActivityItem(Instant at, String actor, String action, String details, String source) {
    }

    public record RegistrationHistoryItem(UUID id, RegistrationStatus status, RegistrationSource source, Instant submittedAt,
                                          Instant reviewedAt, String reviewedBy, String reviewNote) {
    }

    public record FacilityDetail(
            FacilitySummary summary,
            String address, String postalCode, String contactPhone, String contactEmail, Integer declaredCapacity,
            Integer floorCount, String operatingHours, String description, int holdTimeoutSeconds, String statusReason,
            Instant statusChangedAt, Instant updatedAt,
            List<AreaSummary> areas, List<AdminRef> admins, List<StaffSummary> staff, List<PricingSummary> pricing,
            List<PaymentMethodSummary> paymentMethods, PaymentTotals payments, List<SessionSummary> recentSessions,
            List<ActivityItem> activity, List<RegistrationHistoryItem> registrationHistory) {
    }

    // ---- Registrations ----------------------------------------------------------------------------------------

    public record RegistrationResponse(UUID id, RegistrationStatus status, RegistrationSource source, String facilityName,
                                       FacilityType facilityType, String address, String city, String state, String postalCode,
                                       String contactPhone, String contactEmail, Integer declaredCapacity, Integer floorCount,
                                       String operatingHours, String description, int holdTimeoutSeconds, String adminName,
                                       String adminUsername, Instant submittedAt, String invitationIntendedFor,
                                       Instant reviewedAt, String reviewedBy, String reviewNote, UUID facilityId, String facilityCode) {
    }

    public record ReviewDecisionRequest(@Size(max = 500) String note) {
    }

    public record RejectRequest(@NotBlank(message = "Give a reason for the rejection") @Size(min = 5, max = 500) String reason) {
    }

    // ---- Facility administrators --------------------------------------------------------------------------------

    public record AssignedFacility(UUID id, String code, String name, FacilityStatus status, boolean home, Instant assignedAt) {
    }

    public record FacilityAdminSummary(UUID id, String name, String username, boolean active, Instant createdAt, Instant lastLoginAt,
                                       boolean mfaEnabled, List<AssignedFacility> facilities) {
    }

    public record FacilityAdminDetail(FacilityAdminSummary admin, List<ActivityItem> activity) {
    }

    public record CreateFacilityAdminRequest(@NotNull @Valid NewAdminAccount account,
                                             @NotEmpty(message = "Assign at least one facility") List<UUID> facilityIds) {
    }

    public record UpdateAssignmentsRequest(@NotEmpty(message = "Assign at least one facility") List<UUID> facilityIds,
                                           UUID homeFacilityId) {
    }

    public record ChangeActiveRequest(boolean active, @Size(max = 500) String reason) {
    }

    // ---- Overview, analytics, audit, settings -------------------------------------------------------------------

    public record OverviewKpis(long totalFacilities, long activeFacilities, long pendingApprovals, long suspendedFacilities,
                               long deactivatedFacilities, long facilityAdmins, long activeFacilityAdmins, long parkingSlots,
                               int totalCapacity, int occupied, int available, long activeSessions, BigDecimal totalRevenue,
                               BigDecimal revenueLast30Days) {
    }

    public record NamedValue(String name, BigDecimal value) {
    }

    public record CountPoint(LocalDate bucketStart, String label, long count) {
    }

    public record Overview(OverviewKpis kpis, Map<String, Long> facilitiesByStatus, List<NamedValue> topFacilitiesByRevenue,
                           List<CountPoint> registrationsByMonth, List<RegistrationResponse> pendingRegistrations,
                           List<ActivityItem> recentActivity, Instant generatedAt) {
    }

    public record PlatformAnalytics(
            Map<String, Object> filters,
            Map<String, Object> kpis,
            List<Map<String, Object>> series,
            List<Map<String, Object>> facilityComparison,
            List<Map<String, Object>> categoryMix,
            List<Map<String, Object>> paymentMix,
            List<Map<String, Object>> hourly,
            List<CountPoint> registrations,
            Map<String, Long> facilitiesByStatus,
            Instant generatedAt) {
    }

    public record AuditEntry(UUID id, Instant createdAt, UUID actorUserId, String actorUsername, UserRole actorRole,
                             PlatformAuditAction action, String entityType, String entityId, UUID facilityId,
                             String facilityName, AuditOutcome outcome, String details, String ipAddress) {
    }

    public record SettingsResponse(boolean invitationRegistrationEnabled, int defaultInvitationExpiryHours, int maxInvitationUses,
                                   String supportEmail, Instant superAdminBootstrappedAt, Instant updatedAt) {
    }

    public record UpdateSettingsRequest(boolean invitationRegistrationEnabled,
                                        @Min(1) @Max(720) int defaultInvitationExpiryHours,
                                        @Min(1) @Max(1000) int maxInvitationUses,
                                        @Email @Size(max = 150) String supportEmail) {
    }

    // ---- Public discovery -----------------------------------------------------------------------------------------

    public record PublicFacility(UUID id, String code, String name, FacilityType facilityType, String address, String city,
                                 String state, String operatingHours, String description, int totalSpaces, int availableSpaces) {
    }
}
