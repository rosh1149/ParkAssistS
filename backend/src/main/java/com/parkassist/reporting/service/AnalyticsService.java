package com.parkassist.reporting.service;

import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.parking.dto.ParkingAreaResponse;
import com.parkassist.parking.entity.ParkingSession;
import com.parkassist.parking.entity.ParkingSessionStatus;
import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.parking.repository.ParkingSessionRepository;
import com.parkassist.parking.service.ParkingAreaService;
import com.parkassist.payment.entity.Payment;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.entity.PaymentStatus;
import com.parkassist.payment.repository.PaymentRepository;
import com.parkassist.payment.service.SessionChargeService;
import com.parkassist.reporting.dto.AnalyticsResponse;
import com.parkassist.reporting.dto.SessionReportResponse;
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
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Builds the Reports & Analytics datasets from parking sessions and payments.
 *
 * <p>Revenue is counted when the money is settled: completed payments by payment time, minus refunds.
 * Traffic is counted by entry and exit timestamps. All bucketing uses the caller's time zone, so a "day" matches
 * the facility's local calendar.
 */
@Service
public class AnalyticsService {
    public static final long MAX_RANGE_DAYS = 366;
    private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private final ParkingSessionRepository sessionRepository;
    private final PaymentRepository paymentRepository;
    private final ParkingAreaService areaService;
    private final SessionChargeService chargeService;

    public AnalyticsService(ParkingSessionRepository sessionRepository, PaymentRepository paymentRepository,
                            ParkingAreaService areaService, SessionChargeService chargeService) {
        this.sessionRepository = sessionRepository;
        this.paymentRepository = paymentRepository;
        this.areaService = areaService;
        this.chargeService = chargeService;
    }

    public record Query(LocalDate from, LocalDate to, ZoneId zone, String granularity, VehicleCategory category,
                        UUID areaId, PaymentMethod paymentMethod) {
        public Query {
            if (zone == null) zone = ZoneId.of("UTC");
            if (to == null) to = LocalDate.now(zone);
            if (from == null) from = to.minusDays(29);
            if (from.isAfter(to)) throw new BusinessRuleException("INVALID_RANGE", "The start date must be on or before the end date.");
            if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_RANGE_DAYS) {
                throw new BusinessRuleException("INVALID_RANGE", "Choose a range of at most " + MAX_RANGE_DAYS + " days.");
            }
            long days = ChronoUnit.DAYS.between(from, to) + 1;
            if (granularity == null || granularity.isBlank() || granularity.equalsIgnoreCase("AUTO")) {
                granularity = days <= 45 ? "DAY" : days <= 180 ? "WEEK" : "MONTH";
            }
            granularity = granularity.toUpperCase(Locale.ROOT);
            if (!Set.of("DAY", "WEEK", "MONTH").contains(granularity)) {
                throw new BusinessRuleException("INVALID_RANGE", "Granularity must be DAY, WEEK or MONTH.");
            }
        }

        Instant start() {
            return from.atStartOfDay(zone).toInstant();
        }

        Instant end() {
            return to.plusDays(1).atStartOfDay(zone).toInstant();
        }
    }

    @Transactional(readOnly = true)
    public AnalyticsResponse analytics(UUID facilityId, Query query) {
        Instant start = query.start();
        Instant end = query.end();
        Instant now = Instant.now();
        Predicate<ParkingSession> sessionFilter = sessionFilter(query);

        List<ParkingSession> sessions = sessionRepository.findOverlapping(facilityId, start, end).stream()
                .filter(sessionFilter).toList();
        List<Payment> payments = paymentRepository.findAllByFacilityIdAndPaymentTimeBetween(facilityId, start, end).stream()
                .filter(payment -> sessionFilter.test(payment.getSession()))
                .filter(payment -> query.paymentMethod() == null || payment.getPaymentMethod() == query.paymentMethod())
                .toList();
        List<Payment> completed = payments.stream().filter(p -> p.getPaymentStatus() == PaymentStatus.COMPLETED).toList();
        List<Payment> refunds = payments.stream().filter(p -> p.getPaymentStatus() == PaymentStatus.REFUNDED).toList();

        List<ParkingSession> entered = sessions.stream().filter(s -> within(s.getEntryTime(), start, end)).toList();
        List<ParkingSession> exited = sessions.stream().filter(s -> s.getExitTime() != null && within(s.getExitTime(), start, end)).toList();

        BigDecimal gross = sum(completed);
        BigDecimal refunded = sum(refunds);
        BigDecimal net = gross.subtract(refunded);

        // Comparison with the preceding period of equal length.
        long days = ChronoUnit.DAYS.between(query.from(), query.to()) + 1;
        Instant prevStart = query.from().minusDays(days).atStartOfDay(query.zone()).toInstant();
        List<Payment> previousPayments = paymentRepository.findAllByFacilityIdAndPaymentTimeBetween(facilityId, prevStart, start).stream()
                .filter(payment -> sessionFilter.test(payment.getSession()))
                .filter(payment -> query.paymentMethod() == null || payment.getPaymentMethod() == query.paymentMethod())
                .toList();
        BigDecimal previousNet = sum(previousPayments.stream().filter(p -> p.getPaymentStatus() == PaymentStatus.COMPLETED).toList())
                .subtract(sum(previousPayments.stream().filter(p -> p.getPaymentStatus() == PaymentStatus.REFUNDED).toList()));
        long previousEntries = sessionRepository.findOverlapping(facilityId, prevStart, start).stream()
                .filter(sessionFilter).filter(s -> within(s.getEntryTime(), prevStart, start)).count();

        List<ParkingAreaResponse> areas = areaService.list(facilityId).stream()
                .filter(area -> query.areaId() == null || area.id().equals(query.areaId())).toList();
        int capacity = areas.stream().mapToInt(ParkingAreaResponse::totalSpaces).sum();
        int occupied = areas.stream().mapToInt(ParkingAreaResponse::occupiedSpaces).sum();

        List<ParkingSession> active = sessionRepository.findAllByFacilityIdAndStatusFetched(facilityId, ParkingSessionStatus.ACTIVE)
                .stream().filter(sessionFilter).toList();
        List<Payment> pending = paymentRepository.findAllByFacilityIdAndStatus(facilityId, PaymentStatus.PENDING).stream()
                .filter(payment -> sessionFilter.test(payment.getSession())).toList();

        double averageDuration = exited.stream().mapToLong(s -> Duration.between(s.getEntryTime(), s.getExitTime()).toMinutes())
                .average().orElse(0);
        BigDecimal waived = exited.stream().map(ParkingSession::getWaivedAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long overrides = exited.stream().filter(s -> s.getExitOverrideReason() != null).count();

        List<AnalyticsResponse.HourPoint> hourly = hourly(entered, exited, sessions, query, now);
        Integer peakHour = hourly.stream().filter(point -> point.entries() > 0)
                .max(Comparator.comparingLong(AnalyticsResponse.HourPoint::entries)).map(AnalyticsResponse.HourPoint::hour).orElse(null);

        AnalyticsResponse.Kpis kpis = new AnalyticsResponse.Kpis(
                money(gross), money(refunded), money(net), completed.size(), entered.size(), exited.size(),
                round1(averageDuration),
                exited.isEmpty() ? money(BigDecimal.ZERO) : net.divide(BigDecimal.valueOf(exited.size()), 2, RoundingMode.HALF_UP),
                active.size(), capacity, occupied, capacity == 0 ? 0 : round1(occupied * 100.0 / capacity),
                money(sum(pending)), pending.size(), money(waived), overrides, peakHour,
                money(previousNet), previousEntries);

        return new AnalyticsResponse(
                new AnalyticsResponse.Filters(query.from(), query.to(), query.zone().getId(), query.granularity(),
                        query.category() == null ? null : query.category().name(),
                        query.areaId() == null ? null : query.areaId().toString(),
                        query.paymentMethod() == null ? null : query.paymentMethod().name()),
                kpis,
                series(query, completed, refunds, entered, exited),
                areas.stream().map(area -> new AnalyticsResponse.AreaOccupancy(area.id().toString(), area.name(),
                        area.totalSpaces(), area.occupiedSpaces(), area.heldSpaces(), area.blockedSpaces(),
                        Math.max(0, area.totalSpaces() - area.occupiedSpaces() - area.heldSpaces() - area.blockedSpaces()),
                        area.utilizationPercentage(), area.status().name())).toList(),
                categoryMix(entered, completed, refunds),
                paymentMix(completed),
                hourly,
                heatmap(entered, query.zone()),
                areaPerformance(sessions, entered, exited, completed, refunds, areas),
                durationDistribution(exited),
                now);
    }

    @Transactional(readOnly = true)
    public SessionReportResponse sessions(UUID facilityId, Query query, ParkingSessionStatus status, String search, int page, int size) {
        Predicate<ParkingSession> filter = sessionFilter(query);
        String key = search == null ? "" : search.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        Instant start = query.start();
        Instant end = query.end();
        List<ParkingSession> rows = sessionRepository.findOverlapping(facilityId, start, end).stream()
                .filter(filter)
                .filter(s -> within(s.getEntryTime(), start, end) || (s.getExitTime() != null && within(s.getExitTime(), start, end)))
                .filter(s -> status == null || s.getStatus() == status)
                .filter(s -> key.isEmpty()
                        || s.getTicket().getTicketNumber().replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT).contains(key)
                        || (s.getVehicle().getLicensePlate() != null
                        && s.getVehicle().getLicensePlate().replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT).contains(key)))
                .sorted(Comparator.comparing(ParkingSession::getEntryTime).reversed())
                .toList();
        int safeSize = Math.max(1, Math.min(size, 5000));
        int safePage = Math.max(0, page);
        List<ParkingSession> pageRows = rows.stream().skip((long) safePage * safeSize).limit(safeSize).toList();
        Map<UUID, List<Payment>> paymentsBySession = pageRows.isEmpty() ? Map.of()
                : paymentRepository.findAllBySessionIdIn(pageRows.stream().map(ParkingSession::getId).toList()).stream()
                .collect(Collectors.groupingBy(payment -> payment.getSession().getId()));
        Instant now = Instant.now();
        List<SessionReportResponse.Row> items = pageRows.stream().map(session -> {
            List<Payment> payments = paymentsBySession.getOrDefault(session.getId(), List.of());
            BigDecimal paid = sum(payments.stream().filter(p -> p.getPaymentStatus() == PaymentStatus.COMPLETED).toList())
                    .subtract(sum(payments.stream().filter(p -> p.getPaymentStatus() == PaymentStatus.REFUNDED).toList()));
            BigDecimal charge;
            if (session.getFinalCharge() != null) {
                charge = session.getFinalCharge();
            } else if (session.getStatus() == ParkingSessionStatus.ACTIVE) {
                try {
                    charge = chargeService.quote(session, payments, now).charge();
                } catch (RuntimeException exception) {
                    charge = null;
                }
            } else {
                charge = paid;
            }
            Instant until = session.getExitTime() != null ? session.getExitTime() : now;
            String methods = payments.stream().filter(p -> p.getPaymentStatus() != PaymentStatus.FAILED)
                    .map(p -> p.getPaymentMethod().name()).distinct().collect(Collectors.joining(" + "));
            return new SessionReportResponse.Row(session.getId(), session.getTicket().getTicketNumber(),
                    session.getVehicle().getLicensePlate(), session.getVehicle().getCategory().name(), session.getVehicle().isElectric(),
                    session.getArea().getName(), session.getSlot() == null ? null : session.getSlot().getSlotNumber(),
                    session.getEntryTime(), session.getExitTime(), Math.max(0, Duration.between(session.getEntryTime(), until).toMinutes()),
                    session.getStatus().name(), charge == null ? null : money(charge), money(paid),
                    session.getWaivedAmount() == null ? null : money(session.getWaivedAmount()), methods,
                    session.getExitOverrideReason() != null);
        }).toList();
        return new SessionReportResponse(items, rows.size(), safePage, safeSize);
    }

    private Predicate<ParkingSession> sessionFilter(Query query) {
        return session -> (query.category() == null || session.getVehicle().getCategory() == query.category())
                && (query.areaId() == null || session.getArea().getId().equals(query.areaId()));
    }

    private List<AnalyticsResponse.SeriesPoint> series(Query query, List<Payment> completed, List<Payment> refunds,
                                                       List<ParkingSession> entered, List<ParkingSession> exited) {
        Map<LocalDate, long[]> counts = new LinkedHashMap<>();
        Map<LocalDate, BigDecimal> revenue = new LinkedHashMap<>();
        LocalDate cursor = bucket(query.from(), query.granularity());
        while (!cursor.isAfter(query.to())) {
            counts.put(cursor, new long[3]);
            revenue.put(cursor, BigDecimal.ZERO);
            cursor = switch (query.granularity()) {
                case "WEEK" -> cursor.plusWeeks(1);
                case "MONTH" -> cursor.plusMonths(1);
                default -> cursor.plusDays(1);
            };
        }
        for (Payment payment : completed) {
            LocalDate key = bucket(local(payment.getPaymentTime(), query.zone()), query.granularity());
            revenue.computeIfPresent(key, (k, v) -> v.add(payment.getAmount()));
            long[] c = counts.get(key);
            if (c != null) c[0]++;
        }
        for (Payment refund : refunds) {
            revenue.computeIfPresent(bucket(local(refund.getPaymentTime(), query.zone()), query.granularity()),
                    (k, v) -> v.subtract(refund.getAmount()));
        }
        entered.forEach(s -> {
            long[] c = counts.get(bucket(local(s.getEntryTime(), query.zone()), query.granularity()));
            if (c != null) c[1]++;
        });
        exited.forEach(s -> {
            long[] c = counts.get(bucket(local(s.getExitTime(), query.zone()), query.granularity()));
            if (c != null) c[2]++;
        });
        List<AnalyticsResponse.SeriesPoint> points = new ArrayList<>();
        counts.forEach((key, c) -> points.add(new AnalyticsResponse.SeriesPoint(key, label(key, query.granularity()),
                money(revenue.get(key)), c[0], c[1], c[2])));
        return points;
    }

    private List<AnalyticsResponse.HourPoint> hourly(List<ParkingSession> entered, List<ParkingSession> exited,
                                                     List<ParkingSession> overlapping, Query query, Instant now) {
        long[] entries = new long[24];
        long[] exits = new long[24];
        entered.forEach(s -> entries[local(s.getEntryTime(), query.zone()).getHour()]++);
        exited.forEach(s -> exits[local(s.getExitTime(), query.zone()).getHour()]++);
        // Average vehicles present at each clock hour: sample the midpoint of every hour in the range.
        double[] presence = new double[24];
        Instant rangeStart = query.start();
        Instant rangeEnd = query.end().isAfter(now) ? now : query.end();
        long days = Math.max(1, ChronoUnit.DAYS.between(query.from(), query.to()) + 1);
        for (ParkingSession session : overlapping) {
            Instant from = session.getEntryTime().isAfter(rangeStart) ? session.getEntryTime() : rangeStart;
            Instant to = session.getExitTime() == null ? rangeEnd : (session.getExitTime().isBefore(rangeEnd) ? session.getExitTime() : rangeEnd);
            if (!to.isAfter(from)) continue;
            ZonedDateTime sample = from.atZone(query.zone()).truncatedTo(ChronoUnit.HOURS).plusMinutes(30);
            if (sample.toInstant().isBefore(from)) sample = sample.plusHours(1);
            int guard = 0;
            while (sample.toInstant().isBefore(to) && guard++ < 24 * 400) {
                presence[sample.getHour()]++;
                sample = sample.plusHours(1);
            }
        }
        List<AnalyticsResponse.HourPoint> points = new ArrayList<>();
        for (int hour = 0; hour < 24; hour++) {
            points.add(new AnalyticsResponse.HourPoint(hour, entries[hour], exits[hour], round1(presence[hour] / days)));
        }
        return points;
    }

    private List<AnalyticsResponse.HeatCell> heatmap(List<ParkingSession> entered, ZoneId zone) {
        long[][] cells = new long[7][24];
        entered.forEach(s -> {
            ZonedDateTime time = local(s.getEntryTime(), zone);
            cells[time.getDayOfWeek().getValue() - 1][time.getHour()]++;
        });
        List<AnalyticsResponse.HeatCell> result = new ArrayList<>();
        for (int day = 0; day < 7; day++) {
            for (int hour = 0; hour < 24; hour++) {
                result.add(new AnalyticsResponse.HeatCell(day + 1, hour, cells[day][hour]));
            }
        }
        return result;
    }

    private List<AnalyticsResponse.CategoryShare> categoryMix(List<ParkingSession> entered, List<Payment> completed, List<Payment> refunds) {
        Map<VehicleCategory, long[]> counts = new EnumMap<>(VehicleCategory.class);
        Map<VehicleCategory, BigDecimal> revenue = new EnumMap<>(VehicleCategory.class);
        for (VehicleCategory category : VehicleCategory.values()) {
            counts.put(category, new long[1]);
            revenue.put(category, BigDecimal.ZERO);
        }
        entered.forEach(s -> counts.get(s.getVehicle().getCategory())[0]++);
        completed.forEach(p -> revenue.merge(p.getSession().getVehicle().getCategory(), p.getAmount(), BigDecimal::add));
        refunds.forEach(p -> revenue.merge(p.getSession().getVehicle().getCategory(), p.getAmount().negate(), BigDecimal::add));
        return counts.keySet().stream().map(category -> new AnalyticsResponse.CategoryShare(category.name(),
                counts.get(category)[0], money(revenue.get(category)))).toList();
    }

    private List<AnalyticsResponse.MethodShare> paymentMix(List<Payment> completed) {
        Map<PaymentMethod, List<Payment>> byMethod = completed.stream().collect(Collectors.groupingBy(Payment::getPaymentMethod,
                () -> new EnumMap<>(PaymentMethod.class), Collectors.toList()));
        return byMethod.entrySet().stream()
                .map(entry -> new AnalyticsResponse.MethodShare(entry.getKey().name(), entry.getValue().size(), money(sum(entry.getValue()))))
                .sorted(Comparator.comparing(AnalyticsResponse.MethodShare::amount).reversed())
                .toList();
    }

    private List<AnalyticsResponse.AreaPerformance> areaPerformance(List<ParkingSession> overlapping, List<ParkingSession> entered,
                                                                    List<ParkingSession> exited, List<Payment> completed,
                                                                    List<Payment> refunds, List<ParkingAreaResponse> areas) {
        Map<UUID, ParkingAreaResponse> areaById = areas.stream().collect(Collectors.toMap(ParkingAreaResponse::id, a -> a));
        Map<UUID, String> names = new LinkedHashMap<>();
        areas.forEach(area -> names.put(area.id(), area.name()));
        overlapping.forEach(s -> names.putIfAbsent(s.getArea().getId(), s.getArea().getName()));
        List<AnalyticsResponse.AreaPerformance> result = new ArrayList<>();
        names.forEach((id, name) -> {
            long count = entered.stream().filter(s -> s.getArea().getId().equals(id)).count();
            BigDecimal revenue = sum(completed.stream().filter(p -> p.getSession().getArea().getId().equals(id)).toList())
                    .subtract(sum(refunds.stream().filter(p -> p.getSession().getArea().getId().equals(id)).toList()));
            double duration = exited.stream().filter(s -> s.getArea().getId().equals(id))
                    .mapToLong(s -> Duration.between(s.getEntryTime(), s.getExitTime()).toMinutes()).average().orElse(0);
            ParkingAreaResponse area = areaById.get(id);
            result.add(new AnalyticsResponse.AreaPerformance(id.toString(), name, count, money(revenue), round1(duration),
                    area == null ? 0 : area.utilizationPercentage()));
        });
        result.sort(Comparator.comparing(AnalyticsResponse.AreaPerformance::revenue).reversed());
        return result;
    }

    private List<AnalyticsResponse.DurationBucket> durationDistribution(List<ParkingSession> exited) {
        long[] limits = {60, 180, 360, 720, 1440};
        String[] labels = {"< 1 h", "1–3 h", "3–6 h", "6–12 h", "12–24 h", "> 24 h"};
        long[] counts = new long[labels.length];
        exited.forEach(s -> {
            long minutes = Duration.between(s.getEntryTime(), s.getExitTime()).toMinutes();
            int index = 0;
            while (index < limits.length && minutes >= limits[index]) index++;
            counts[index]++;
        });
        List<AnalyticsResponse.DurationBucket> result = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) result.add(new AnalyticsResponse.DurationBucket(labels[i], counts[i]));
        return result;
    }

    private static LocalDate bucket(ZonedDateTime time, String granularity) {
        return bucket(time.toLocalDate(), granularity);
    }

    private static LocalDate bucket(LocalDate date, String granularity) {
        return switch (granularity) {
            case "WEEK" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case "MONTH" -> date.withDayOfMonth(1);
            default -> date;
        };
    }

    private static String label(LocalDate key, String granularity) {
        return switch (granularity) {
            case "WEEK" -> "Wk of " + DAY_LABEL.format(key);
            case "MONTH" -> MONTH_LABEL.format(key);
            default -> DAY_LABEL.format(key);
        };
    }

    private static ZonedDateTime local(Instant instant, ZoneId zone) {
        return instant.atZone(zone);
    }

    private static boolean within(Instant value, Instant start, Instant end) {
        return value != null && !value.isBefore(start) && value.isBefore(end);
    }

    private static BigDecimal sum(List<Payment> payments) {
        return payments.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
