package com.parkassist.reporting.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Paged, filterable session records for the reports table and CSV export. */
public record SessionReportResponse(List<Row> items, long total, int page, int size) {
    public record Row(UUID sessionId, String ticketNumber, String licensePlate, String vehicleCategory, boolean electric,
                      String areaName, String slotNumber, Instant entryTime, Instant exitTime, long durationMinutes,
                      String status, BigDecimal charge, BigDecimal paid, BigDecimal waived, String paymentMethods,
                      boolean overridden) {
    }
}
