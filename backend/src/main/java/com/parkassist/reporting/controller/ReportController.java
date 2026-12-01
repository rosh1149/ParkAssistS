package com.parkassist.reporting.controller;

import com.parkassist.audit.dto.AuditLogResponse;
import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.parking.entity.ParkingSessionStatus;
import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.reporting.dto.AnalyticsResponse;
import com.parkassist.reporting.dto.FacilitySummaryResponse;
import com.parkassist.reporting.dto.ParkingHistoryResponse;
import com.parkassist.reporting.dto.SessionReportResponse;
import com.parkassist.reporting.service.AnalyticsService;
import com.parkassist.reporting.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/reports")
@PreAuthorize("hasRole('ADMIN')")
public class ReportController {
    private final ReportService reportService;
    private final AnalyticsService analyticsService;

    public ReportController(ReportService reportService, AnalyticsService analyticsService) {
        this.reportService = reportService;
        this.analyticsService = analyticsService;
    }

    @GetMapping("/summary")
    public FacilitySummaryResponse summary(@AuthenticationPrincipal Jwt jwt) {
        return reportService.summary(AuthenticatedUser.from(jwt).facilityId());
    }

    @GetMapping("/parking-history")
    public List<ParkingHistoryResponse> history(@AuthenticationPrincipal Jwt jwt) {
        return reportService.history(AuthenticatedUser.from(jwt).facilityId());
    }

    @GetMapping("/staff-activity")
    public List<AuditLogResponse> staffActivity(@AuthenticationPrincipal Jwt jwt) {
        return reportService.staffActivity(AuthenticatedUser.from(jwt).facilityId());
    }

    @GetMapping("/analytics")
    public AnalyticsResponse analytics(@AuthenticationPrincipal Jwt jwt,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                       @RequestParam(required = false) String tz,
                                       @RequestParam(required = false) String granularity,
                                       @RequestParam(required = false) VehicleCategory vehicleCategory,
                                       @RequestParam(required = false) UUID areaId,
                                       @RequestParam(required = false) PaymentMethod paymentMethod) {
        return analyticsService.analytics(AuthenticatedUser.from(jwt).facilityId(),
                new AnalyticsService.Query(from, to, zone(tz), granularity, vehicleCategory, areaId, paymentMethod));
    }

    @GetMapping("/sessions")
    public SessionReportResponse sessions(@AuthenticationPrincipal Jwt jwt,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                          @RequestParam(required = false) String tz,
                                          @RequestParam(required = false) VehicleCategory vehicleCategory,
                                          @RequestParam(required = false) UUID areaId,
                                          @RequestParam(required = false) ParkingSessionStatus status,
                                          @RequestParam(required = false) String search,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "50") int size) {
        return analyticsService.sessions(AuthenticatedUser.from(jwt).facilityId(),
                new AnalyticsService.Query(from, to, zone(tz), null, vehicleCategory, areaId, null), status, search, page, size);
    }

    private static ZoneId zone(String tz) {
        if (tz == null || tz.isBlank()) return ZoneId.of("UTC");
        try {
            return ZoneId.of(tz);
        } catch (DateTimeException exception) {
            throw new BusinessRuleException("INVALID_TIMEZONE", "Unknown time zone: " + tz);
        }
    }
}
