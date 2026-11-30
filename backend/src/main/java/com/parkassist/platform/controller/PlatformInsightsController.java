package com.parkassist.platform.controller;

import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.platform.dto.PlatformDtos.*;
import com.parkassist.platform.entity.AuditOutcome;
import com.parkassist.platform.entity.PlatformAuditAction;
import com.parkassist.platform.service.PlatformActorResolver;
import com.parkassist.platform.service.PlatformAnalyticsService;
import com.parkassist.platform.service.PlatformAuditQueryService;
import com.parkassist.platform.service.PlatformSettingsService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/** Overview, analytics, audit log and platform settings. */
@RestController
@RequestMapping("/platform")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlatformInsightsController {
    private final PlatformAnalyticsService analyticsService;
    private final PlatformAuditQueryService auditQueryService;
    private final PlatformSettingsService settingsService;
    private final PlatformActorResolver actors;

    public PlatformInsightsController(PlatformAnalyticsService analyticsService, PlatformAuditQueryService auditQueryService,
                                      PlatformSettingsService settingsService, PlatformActorResolver actors) {
        this.analyticsService = analyticsService;
        this.auditQueryService = auditQueryService;
        this.settingsService = settingsService;
        this.actors = actors;
    }

    @GetMapping("/overview")
    public Overview overview(@RequestParam(required = false) String tz) {
        return analyticsService.overview(zone(tz));
    }

    @GetMapping("/analytics")
    public PlatformAnalytics analytics(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                       @RequestParam(required = false) String tz, @RequestParam(required = false) String granularity,
                                       @RequestParam(required = false) List<UUID> facilityIds) {
        return analyticsService.analytics(from, to, zone(tz), granularity, facilityIds);
    }

    @GetMapping("/audit-logs")
    public PageResponse<AuditEntry> audit(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                          @RequestParam(required = false) String tz, @RequestParam(required = false) PlatformAuditAction action,
                                          @RequestParam(required = false) String actor, @RequestParam(required = false) UUID facilityId,
                                          @RequestParam(required = false) AuditOutcome outcome,
                                          @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        ZoneId zone = zone(tz);
        return auditQueryService.search(from == null ? null : from.atStartOfDay(zone).toInstant(),
                to == null ? null : to.plusDays(1).atStartOfDay(zone).toInstant(), action, actor, facilityId, outcome, page, size);
    }

    @GetMapping("/settings")
    public SettingsResponse settings() {
        return settingsService.get();
    }

    @PutMapping("/settings")
    public SettingsResponse updateSettings(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateSettingsRequest request) {
        return settingsService.update(request, actors.resolve(jwt));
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
