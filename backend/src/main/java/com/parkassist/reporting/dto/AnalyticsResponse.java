package com.parkassist.reporting.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Dashboard analytics for one facility and filter selection. Every figure comes from stored records. */
public record AnalyticsResponse(
        Filters filters,
        Kpis kpis,
        List<SeriesPoint> series,
        List<AreaOccupancy> occupancyByArea,
        List<CategoryShare> categoryMix,
        List<MethodShare> paymentMix,
        List<HourPoint> hourly,
        List<HeatCell> heatmap,
        List<AreaPerformance> areaPerformance,
        List<DurationBucket> durationDistribution,
        Instant generatedAt
) {
    public record Filters(LocalDate from, LocalDate to, String timezone, String granularity, String vehicleCategory,
                          String areaId, String paymentMethod) {
    }

    public record Kpis(BigDecimal grossRevenue, BigDecimal refunds, BigDecimal netRevenue, long transactions,
                       long entries, long exits, double averageDurationMinutes, BigDecimal averageRevenuePerExit,
                       long activeNow, int capacity, int occupiedNow, double occupancyNowPercent,
                       BigDecimal pendingVerificationAmount, long pendingVerificationCount,
                       BigDecimal waivedAmount, long overrideExits, Integer peakHour,
                       BigDecimal previousNetRevenue, long previousEntries) {
    }

    public record SeriesPoint(LocalDate bucketStart, String label, BigDecimal revenue, long transactions, long entries, long exits) {
    }

    public record AreaOccupancy(String areaId, String areaName, int capacity, int occupied, int held, int blocked,
                                int available, double utilization, String status) {
    }

    public record CategoryShare(String category, long entries, BigDecimal revenue) {
    }

    public record MethodShare(String method, long count, BigDecimal amount) {
    }

    public record HourPoint(int hour, long entries, long exits, double averageOccupancy) {
    }

    public record HeatCell(int dayOfWeek, int hour, long entries) {
    }

    public record AreaPerformance(String areaId, String areaName, long sessions, BigDecimal revenue,
                                  double averageDurationMinutes, double utilizationNow) {
    }

    public record DurationBucket(String label, long sessions) {
    }
}
