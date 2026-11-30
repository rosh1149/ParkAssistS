package com.parkassist.platform.service;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Aggregate figures per facility, computed in SQL. Capacity follows the existing facility summary rules: slots in
 * slot-based areas plus the capacity of capacity-based areas; free spaces in blocked areas count as blocked.
 * Revenue counts completed payments minus refunds; pending and failed payments are excluded.
 */
@Component
public class PlatformStatsQueries {
    private final NamedParameterJdbcTemplate jdbc;

    public PlatformStatsQueries(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Occupancy(int capacity, int occupied, int held, int blocked, int slots) {
        public int available() {
            return Math.max(0, capacity - occupied - held - blocked);
        }

        Occupancy plus(Occupancy other) {
            return new Occupancy(capacity + other.capacity, occupied + other.occupied, held + other.held,
                    blocked + other.blocked, slots + other.slots);
        }

        static final Occupancy EMPTY = new Occupancy(0, 0, 0, 0, 0);
    }

    /** Occupancy per facility; {@code facilityIds} null means all facilities. */
    public Map<UUID, Occupancy> occupancy(Collection<UUID> facilityIds) {
        Map<UUID, Occupancy> result = new HashMap<>();
        MapSqlParameterSource params = new MapSqlParameterSource("ids", facilityIds);
        String filter = facilityIds == null ? "" : " and a.facility_id in (:ids)";
        if (facilityIds != null && facilityIds.isEmpty()) return result;
        jdbc.query("""
                select a.facility_id,
                       count(s.id) as total,
                       count(*) filter (where s.status = 'OCCUPIED') as occupied,
                       count(*) filter (where s.status = 'HELD') as held,
                       count(*) filter (where s.status = 'BLOCKED' or (a.status = 'BLOCKED' and s.status = 'AVAILABLE')) as blocked
                from parking_slots s join parking_areas a on a.id = s.area_id
                where a.area_type = 'SLOT_BASED'""" + filter + " group by a.facility_id", params, row -> {
            int total = row.getInt("total");
            result.merge((UUID) row.getObject("facility_id"),
                    new Occupancy(total, row.getInt("occupied"), row.getInt("held"), row.getInt("blocked"), total), Occupancy::plus);
        });
        jdbc.query("""
                select a.facility_id,
                       coalesce(sum(a.max_capacity), 0) as capacity,
                       coalesce(sum(a.current_occupancy), 0) as occupied,
                       coalesce(sum(case when a.status = 'BLOCKED' then a.max_capacity - a.current_occupancy else 0 end), 0) as blocked
                from parking_areas a where a.area_type = 'CAPACITY_BASED'""" + filter + " group by a.facility_id", params, row -> {
            result.merge((UUID) row.getObject("facility_id"),
                    new Occupancy(row.getInt("capacity"), row.getInt("occupied"), 0, row.getInt("blocked"), 0), Occupancy::plus);
        });
        return result;
    }

    public Occupancy totalOccupancy(Collection<UUID> facilityIds) {
        return occupancy(facilityIds).values().stream().reduce(Occupancy.EMPTY, Occupancy::plus);
    }

    public Map<UUID, Long> activeSessions(Collection<UUID> facilityIds) {
        Map<UUID, Long> result = new HashMap<>();
        if (facilityIds != null && facilityIds.isEmpty()) return result;
        jdbc.query("select facility_id, count(*) as n from parking_sessions where status = 'ACTIVE'"
                        + (facilityIds == null ? "" : " and facility_id in (:ids)") + " group by facility_id",
                new MapSqlParameterSource("ids", facilityIds),
                row -> { result.put((UUID) row.getObject("facility_id"), row.getLong("n")); });
        return result;
    }

    /** Net verified revenue per facility in [from, to); null bounds mean all time. */
    public Map<UUID, BigDecimal> revenue(Collection<UUID> facilityIds, Instant from, Instant to) {
        Map<UUID, BigDecimal> result = new HashMap<>();
        if (facilityIds != null && facilityIds.isEmpty()) return result;
        StringBuilder sql = new StringBuilder("""
                select s.facility_id,
                       coalesce(sum(case when p.payment_status = 'COMPLETED' then p.amount
                                         when p.payment_status = 'REFUNDED' then -p.amount else 0 end), 0) as net
                from payments p join parking_sessions s on s.id = p.session_id where 1 = 1""");
        MapSqlParameterSource params = new MapSqlParameterSource("ids", facilityIds);
        if (facilityIds != null) sql.append(" and s.facility_id in (:ids)");
        if (from != null) {
            sql.append(" and p.payment_time >= :from");
            params.addValue("from", Timestamp.from(from));
        }
        if (to != null) {
            sql.append(" and p.payment_time < :to");
            params.addValue("to", Timestamp.from(to));
        }
        sql.append(" group by s.facility_id");
        jdbc.query(sql.toString(), params, row -> { result.put((UUID) row.getObject("facility_id"), row.getBigDecimal("net")); });
        return result;
    }

    public long countSlots() {
        Long count = jdbc.getJdbcTemplate().queryForObject("select count(*) from parking_slots", Long.class);
        return count == null ? 0 : count;
    }

    public long countDistinctAdmins() {
        Long count = jdbc.getJdbcTemplate().queryForObject("select count(*) from users where role = 'ADMIN'", Long.class);
        return count == null ? 0 : count;
    }

    public Map<UUID, Long> staffCounts(Collection<UUID> facilityIds) {
        Map<UUID, Long> result = new HashMap<>();
        if (facilityIds == null || facilityIds.isEmpty()) return result;
        jdbc.query("select facility_id, count(*) as n from users where role in ('STAFF_ENTRY', 'STAFF_EXIT') and facility_id in (:ids) group by facility_id",
                new MapSqlParameterSource("ids", facilityIds),
                row -> { result.put((UUID) row.getObject("facility_id"), row.getLong("n")); });
        return result;
    }
}
