package com.parkassist.platform.service;

import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.FacilityStatus;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.parking.entity.ParkingSession;
import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.parking.repository.ParkingSessionRepository;
import com.parkassist.payment.entity.Payment;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.entity.PaymentStatus;
import com.parkassist.payment.repository.PaymentRepository;
import com.parkassist.platform.dto.PlatformDtos.ActivityItem;
import com.parkassist.platform.dto.PlatformDtos.CountPoint;
import com.parkassist.platform.dto.PlatformDtos.NamedValue;
import com.parkassist.platform.dto.PlatformDtos.Overview;
import com.parkassist.platform.dto.PlatformDtos.OverviewKpis;
import com.parkassist.platform.dto.PlatformDtos.PlatformAnalytics;
import com.parkassist.platform.entity.RegistrationStatus;
import com.parkassist.platform.repository.FacilityRegistrationRequestRepository;
import com.parkassist.platform.repository.PlatformAuditLogRepository;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Platform-wide dashboards across facilities. Revenue is verified revenue: completed payments minus refunds,
 * excluding pending (unverified) and failed payments. Utilisation is the average share of current capacity
 * occupied, sampled hourly from session entry and exit times.
 */
@Service
public class PlatformAnalyticsService {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private final FacilityRepository facilityRepository;
    private final ParkingSessionRepository sessionRepository;
    private final PaymentRepository paymentRepository;
    private final FacilityRegistrationRequestRepository requestRepository;
    private final PlatformAuditLogRepository auditRepository;
    private final UserRepository userRepository;
    private final PlatformStatsQueries stats;

    public PlatformAnalyticsService(FacilityRepository facilityRepository, ParkingSessionRepository sessionRepository,
                                    PaymentRepository paymentRepository, FacilityRegistrationRequestRepository requestRepository,
                                    PlatformAuditLogRepository auditRepository, UserRepository userRepository, PlatformStatsQueries stats) {
        this.facilityRepository = facilityRepository;
        this.sessionRepository = sessionRepository;
        this.paymentRepository = paymentRepository;
        this.requestRepository = requestRepository;
        this.auditRepository = auditRepository;
        this.userRepository = userRepository;
        this.stats = stats;
    }

    @Transactional(readOnly = true)
    public Overview overview(ZoneId zone) {
        List<Facility> facilities = facilityRepository.findAll();
        Map<String, Long> byStatus = byStatus(facilities);
        PlatformStatsQueries.Occupancy occupancy = stats.totalOccupancy(null);
        long active = stats.activeSessions(null).values().stream().mapToLong(Long::longValue).sum();
        Instant now = Instant.now();
        Map<UUID, BigDecimal> revenueAll = stats.revenue(null, null, null);
        Map<UUID, BigDecimal> revenue30 = stats.revenue(null, now.minus(Duration.ofDays(30)), now);
        OverviewKpis kpis = new OverviewKpis(facilities.size(), byStatus.get("ACTIVE"), requestRepository.countByStatus(RegistrationStatus.PENDING),
                byStatus.get("SUSPENDED"), byStatus.get("DEACTIVATED"), userRepository.countByRole(UserRole.ADMIN),
                userRepository.countByRoleAndActiveTrue(UserRole.ADMIN), stats.countSlots(), occupancy.capacity(), occupancy.occupied(),
                occupancy.available(), active, money(sum(revenueAll.values())), money(sum(revenue30.values())));
        Map<UUID, Facility> byId = facilities.stream().collect(Collectors.toMap(Facility::getId, Function.identity()));
        List<NamedValue> top = revenue30.entrySet().stream()
                .filter(e -> byId.containsKey(e.getKey()))
                .sorted(Map.Entry.<UUID, BigDecimal>comparingByValue().reversed())
                .limit(5)
                .map(e -> new NamedValue(byId.get(e.getKey()).getName(), money(e.getValue())))
                .toList();
        LocalDate firstMonth = LocalDate.now(zone).withDayOfMonth(1).minusMonths(11);
        List<CountPoint> registrations = countByBucket(facilityRepository.createdSince(firstMonth.atStartOfDay(zone).toInstant()),
                firstMonth, LocalDate.now(zone), "MONTH", zone);
        List<com.parkassist.platform.dto.PlatformDtos.RegistrationResponse> pending = requestRepository
                .findAllByStatusOrderBySubmittedAtDesc(RegistrationStatus.PENDING, PageRequest.of(0, 5)).getContent().stream()
                .map(RegistrationReviewService::response).toList();
        List<ActivityItem> recent = auditRepository.findAll(PageRequest.of(0, 10, Sort.by("createdAt").descending())).stream()
                .map(log -> new ActivityItem(log.getCreatedAt(), log.getActorUsername(), log.getAction().name(),
                        (log.getFacilityName() == null ? "" : log.getFacilityName() + (log.getDetails() == null ? "" : ": "))
                                + (log.getDetails() == null ? "" : log.getDetails()), log.getOutcome().name()))
                .toList();
        return new Overview(kpis, byStatus, top, registrations, pending, recent, now);
    }

    @Transactional(readOnly = true)
    public PlatformAnalytics analytics(LocalDate from, LocalDate to, ZoneId zone, String granularity, Collection<UUID> facilityIds) {
        if (zone == null) zone = ZoneId.of("UTC");
        if (to == null) to = LocalDate.now(zone);
        if (from == null) from = to.minusDays(29);
        if (from.isAfter(to)) throw new BusinessRuleException("INVALID_RANGE", "The start date must be on or before the end date.");
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days > 366) throw new BusinessRuleException("INVALID_RANGE", "Choose a range of at most 366 days.");
        String grain = granularity == null || granularity.isBlank() || granularity.equalsIgnoreCase("AUTO")
                ? (days <= 45 ? "DAY" : days <= 180 ? "WEEK" : "MONTH") : granularity.toUpperCase(Locale.ROOT);
        if (!Set.of("DAY", "WEEK", "MONTH").contains(grain)) throw new BusinessRuleException("INVALID_RANGE", "Granularity must be DAY, WEEK or MONTH.");

        List<Facility> all = facilityRepository.findAll();
        List<Facility> scope = facilityIds == null || facilityIds.isEmpty() ? all
                : all.stream().filter(f -> facilityIds.contains(f.getId())).toList();
        List<UUID> ids = scope.stream().map(Facility::getId).toList();
        Instant start = from.atStartOfDay(zone).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(zone).toInstant();
        Instant now = Instant.now();
        Instant sampleEnd = end.isAfter(now) ? now : end;

        List<ParkingSession> sessions = ids.isEmpty() ? List.of() : sessionRepository.findOverlappingInFacilities(ids, start, end);
        List<Payment> payments = ids.isEmpty() ? List.of() : paymentRepository.findAllInFacilitiesBetween(ids, start, end);
        List<Payment> completed = payments.stream().filter(p -> p.getPaymentStatus() == PaymentStatus.COMPLETED).toList();
        List<Payment> refunds = payments.stream().filter(p -> p.getPaymentStatus() == PaymentStatus.REFUNDED).toList();
        List<ParkingSession> entered = sessions.stream().filter(s -> within(s.getEntryTime(), start, end)).toList();
        List<ParkingSession> exited = sessions.stream().filter(s -> s.getExitTime() != null && within(s.getExitTime(), start, end)).toList();

        Map<UUID, PlatformStatsQueries.Occupancy> occupancy = stats.occupancy(ids);
        int capacity = occupancy.values().stream().mapToInt(PlatformStatsQueries.Occupancy::capacity).sum();
        int occupied = occupancy.values().stream().mapToInt(PlatformStatsQueries.Occupancy::occupied).sum();

        // Hourly presence samples per facility and per bucket.
        Map<UUID, Long> presenceByFacility = new HashMap<>();
        Map<LocalDate, long[]> bucketPresence = new LinkedHashMap<>();
        for (ParkingSession session : sessions) {
            Instant a = session.getEntryTime().isAfter(start) ? session.getEntryTime() : start;
            Instant b = session.getExitTime() == null ? sampleEnd : (session.getExitTime().isBefore(sampleEnd) ? session.getExitTime() : sampleEnd);
            if (!b.isAfter(a)) continue;
            ZonedDateTime sample = a.atZone(zone).truncatedTo(ChronoUnit.HOURS).plusMinutes(30);
            if (sample.toInstant().isBefore(a)) sample = sample.plusHours(1);
            int guard = 0;
            while (sample.toInstant().isBefore(b) && guard++ < 24 * 400) {
                presenceByFacility.merge(session.getFacility().getId(), 1L, Long::sum);
                bucketPresence.computeIfAbsent(bucket(sample.toLocalDate(), grain), k -> new long[1])[0]++;
                sample = sample.plusHours(1);
            }
        }
        long sampledHours = Math.max(1, Duration.between(start, sampleEnd).toHours());

        BigDecimal gross = sum(completed.stream().map(Payment::getAmount).toList());
        BigDecimal refunded = sum(refunds.stream().map(Payment::getAmount).toList());
        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("netRevenue", money(gross.subtract(refunded)));
        kpis.put("grossRevenue", money(gross));
        kpis.put("refunds", money(refunded));
        kpis.put("transactions", completed.size());
        kpis.put("entries", entered.size());
        kpis.put("exits", exited.size());
        kpis.put("averageDurationMinutes", round1(exited.stream().mapToLong(s -> Duration.between(s.getEntryTime(), s.getExitTime()).toMinutes()).average().orElse(0)));
        kpis.put("activeSessions", stats.activeSessions(ids).values().stream().mapToLong(Long::longValue).sum());
        kpis.put("capacity", capacity);
        kpis.put("occupiedNow", occupied);
        kpis.put("occupancyNowPercent", capacity == 0 ? 0 : round1(occupied * 100.0 / capacity));
        kpis.put("averageUtilizationPercent", capacity == 0 ? 0 : round1(presenceByFacility.values().stream().mapToLong(Long::longValue).sum() * 100.0 / (sampledHours * capacity)));
        kpis.put("facilitiesInScope", scope.size());
        kpis.put("newFacilities", scope.stream().filter(f -> within(f.getCreatedAt(), start, end)).count());
        kpis.put("pendingVerificationAmount", money(sum(payments.stream().filter(p -> p.getPaymentStatus() == PaymentStatus.PENDING).map(Payment::getAmount).toList())));

        // Time series
        Map<LocalDate, Map<String, Object>> series = new LinkedHashMap<>();
        for (LocalDate cursor = bucket(from, grain); !cursor.isAfter(to); cursor = next(cursor, grain)) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("bucketStart", cursor);
            point.put("label", label(cursor, grain));
            point.put("revenue", BigDecimal.ZERO);
            point.put("entries", 0L);
            point.put("exits", 0L);
            series.put(cursor, point);
        }
        final ZoneId z = zone;
        completed.forEach(p -> addMoney(series, bucket(p.getPaymentTime().atZone(z).toLocalDate(), grain), p.getAmount()));
        refunds.forEach(p -> addMoney(series, bucket(p.getPaymentTime().atZone(z).toLocalDate(), grain), p.getAmount().negate()));
        entered.forEach(s -> addCount(series, bucket(s.getEntryTime().atZone(z).toLocalDate(), grain), "entries"));
        exited.forEach(s -> addCount(series, bucket(s.getExitTime().atZone(z).toLocalDate(), grain), "exits"));
        for (Map.Entry<LocalDate, Map<String, Object>> entry : series.entrySet()) {
            LocalDate bucketStart = entry.getKey();
            Instant bStart = bucketStart.atStartOfDay(zone).toInstant();
            Instant bEnd = next(bucketStart, grain).atStartOfDay(zone).toInstant();
            if (bStart.isBefore(start)) bStart = start;
            if (bEnd.isAfter(sampleEnd)) bEnd = sampleEnd;
            long hours = Math.max(0, Duration.between(bStart, bEnd).toHours());
            long presence = bucketPresence.getOrDefault(bucketStart, new long[1])[0];
            entry.getValue().put("utilizationPercent", hours == 0 || capacity == 0 ? null : round1(presence * 100.0 / (hours * capacity)));
            entry.getValue().put("revenue", money((BigDecimal) entry.getValue().get("revenue")));
        }

        // Facility comparison
        Map<UUID, BigDecimal> revenueByFacility = new HashMap<>();
        completed.forEach(p -> revenueByFacility.merge(p.getSession().getFacility().getId(), p.getAmount(), BigDecimal::add));
        refunds.forEach(p -> revenueByFacility.merge(p.getSession().getFacility().getId(), p.getAmount().negate(), BigDecimal::add));
        Map<UUID, Long> entriesByFacility = entered.stream().collect(Collectors.groupingBy(s -> s.getFacility().getId(), Collectors.counting()));
        Map<UUID, Long> exitsByFacility = exited.stream().collect(Collectors.groupingBy(s -> s.getFacility().getId(), Collectors.counting()));
        Map<UUID, Double> stayByFacility = exited.stream().collect(Collectors.groupingBy(s -> s.getFacility().getId(),
                Collectors.averagingLong(s -> Duration.between(s.getEntryTime(), s.getExitTime()).toMinutes())));
        List<Map<String, Object>> comparison = new ArrayList<>();
        for (Facility facility : scope) {
            PlatformStatsQueries.Occupancy o = occupancy.get(facility.getId());
            int cap = o == null ? 0 : o.capacity();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("facilityId", facility.getId());
            row.put("code", facility.getCode());
            row.put("name", facility.getName());
            row.put("city", facility.getCity());
            row.put("status", facility.getStatus());
            row.put("revenue", money(revenueByFacility.getOrDefault(facility.getId(), BigDecimal.ZERO)));
            row.put("entries", entriesByFacility.getOrDefault(facility.getId(), 0L));
            row.put("exits", exitsByFacility.getOrDefault(facility.getId(), 0L));
            row.put("averageDurationMinutes", round1(stayByFacility.getOrDefault(facility.getId(), 0.0)));
            row.put("capacity", cap);
            row.put("occupiedNow", o == null ? 0 : o.occupied());
            row.put("occupancyNowPercent", cap == 0 ? 0 : round1((o == null ? 0 : o.occupied()) * 100.0 / cap));
            row.put("averageUtilizationPercent", cap == 0 ? 0 : round1(presenceByFacility.getOrDefault(facility.getId(), 0L) * 100.0 / (sampledHours * cap)));
            comparison.add(row);
        }
        comparison.sort(Comparator.comparing((Map<String, Object> r) -> (BigDecimal) r.get("revenue")).reversed());

        // Mixes and patterns
        List<Map<String, Object>> categoryMix = new ArrayList<>();
        Map<VehicleCategory, Long> categoryCounts = new EnumMap<>(VehicleCategory.class);
        entered.forEach(s -> categoryCounts.merge(s.getVehicle().getCategory(), 1L, Long::sum));
        for (VehicleCategory category : VehicleCategory.values()) {
            categoryMix.add(Map.of("category", category.name(), "entries", categoryCounts.getOrDefault(category, 0L)));
        }
        Map<PaymentMethod, List<Payment>> byMethod = completed.stream().collect(Collectors.groupingBy(Payment::getPaymentMethod,
                () -> new EnumMap<>(PaymentMethod.class), Collectors.toList()));
        List<Map<String, Object>> paymentMix = byMethod.entrySet().stream()
                .map(e -> Map.<String, Object>of("method", e.getKey().name(), "count", e.getValue().size(),
                        "amount", money(sum(e.getValue().stream().map(Payment::getAmount).toList()))))
                .sorted(Comparator.comparing((Map<String, Object> m) -> (BigDecimal) m.get("amount")).reversed())
                .toList();
        long[] hourEntries = new long[24];
        long[] hourExits = new long[24];
        entered.forEach(s -> hourEntries[s.getEntryTime().atZone(z).getHour()]++);
        exited.forEach(s -> hourExits[s.getExitTime().atZone(z).getHour()]++);
        List<Map<String, Object>> hourly = new ArrayList<>();
        for (int h = 0; h < 24; h++) hourly.add(Map.of("hour", h, "entries", hourEntries[h], "exits", hourExits[h]));

        List<Instant> created = all.stream().map(Facility::getCreatedAt).filter(t -> within(t, start, end)).toList();
        List<CountPoint> registrations = countByBucket(created, from, to, grain, zone);

        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("from", from);
        filters.put("to", to);
        filters.put("timezone", zone.getId());
        filters.put("granularity", grain);
        filters.put("facilityIds", ids.size() == all.size() ? List.of() : ids);
        return new PlatformAnalytics(filters, kpis, new ArrayList<>(series.values()), comparison, categoryMix, paymentMix, hourly,
                registrations, byStatus(all), now);
    }

    private Map<String, Long> byStatus(List<Facility> facilities) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (FacilityStatus status : FacilityStatus.values()) counts.put(status.name(), 0L);
        facilities.forEach(f -> counts.merge(f.getStatus().name(), 1L, Long::sum));
        counts.put("PENDING", requestRepository.countByStatus(RegistrationStatus.PENDING));
        counts.put("REJECTED", requestRepository.countByStatus(RegistrationStatus.REJECTED));
        return counts;
    }

    private static List<CountPoint> countByBucket(List<Instant> times, LocalDate from, LocalDate to, String grain, ZoneId zone) {
        Map<LocalDate, long[]> counts = new LinkedHashMap<>();
        for (LocalDate cursor = bucket(from, grain); !cursor.isAfter(to); cursor = next(cursor, grain)) counts.put(cursor, new long[1]);
        times.forEach(t -> {
            long[] c = counts.get(bucket(t.atZone(zone).toLocalDate(), grain));
            if (c != null) c[0]++;
        });
        List<CountPoint> points = new ArrayList<>();
        counts.forEach((k, v) -> points.add(new CountPoint(k, label(k, grain), v[0])));
        return points;
    }

    @SuppressWarnings("unchecked")
    private static void addMoney(Map<LocalDate, Map<String, Object>> series, LocalDate key, BigDecimal amount) {
        Map<String, Object> point = series.get(key);
        if (point != null) point.put("revenue", ((BigDecimal) point.get("revenue")).add(amount));
    }

    private static void addCount(Map<LocalDate, Map<String, Object>> series, LocalDate key, String field) {
        Map<String, Object> point = series.get(key);
        if (point != null) point.put(field, (Long) point.get(field) + 1);
    }

    private static LocalDate bucket(LocalDate date, String grain) {
        return switch (grain) {
            case "WEEK" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case "MONTH" -> date.withDayOfMonth(1);
            default -> date;
        };
    }

    private static LocalDate next(LocalDate date, String grain) {
        return switch (grain) {
            case "WEEK" -> date.plusWeeks(1);
            case "MONTH" -> date.plusMonths(1);
            default -> date.plusDays(1);
        };
    }

    private static String label(LocalDate date, String grain) {
        return switch (grain) {
            case "WEEK" -> "Wk of " + DAY.format(date);
            case "MONTH" -> MONTH.format(date);
            default -> DAY.format(date);
        };
    }

    private static boolean within(Instant value, Instant start, Instant end) {
        return value != null && !value.isBefore(start) && value.isBefore(end);
    }

    private static BigDecimal sum(Collection<BigDecimal> values) {
        return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
