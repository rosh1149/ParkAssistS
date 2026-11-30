package com.parkassist.reporting.controller;

import com.parkassist.audit.dto.AuditLogResponse;
import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.reporting.dto.FacilitySummaryResponse;
import com.parkassist.reporting.dto.ParkingHistoryResponse;
import com.parkassist.reporting.service.ReportService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/reports")
@PreAuthorize("hasRole('ADMIN')")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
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
}
