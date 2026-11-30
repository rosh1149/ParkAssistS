package com.parkassist.common.config;

import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.parking.entity.FeatureCategory;
import com.parkassist.parking.entity.FeatureLocationStatus;
import com.parkassist.parking.entity.FeatureStatus;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.entity.PaymentStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Keeps PostgreSQL enum CHECK constraints in line with the Java enums on development databases.
 *
 * <p>Hibernate's {@code ddl-auto=update} adds new tables and columns but never widens an existing
 * {@code CHECK (column IN (...))} constraint. Without this step, an existing database would reject new values
 * such as {@code BANK_TRANSFER}. This step only widens constraints to the current enum values. It never changes or
 * deletes data, and it is skipped for constraints that already allow every value.
 *
 * <p>Set {@code app.schema.sync-enum-checks=false} to turn it off when schema changes are applied only through
 * {@code db/migration/V20261201_01__payments_features_analytics.sql}.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@ConditionalOnProperty(name = "app.schema.sync-enum-checks", havingValue = "true", matchIfMissing = true)
public class EnumCheckConstraintSynchronizer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(EnumCheckConstraintSynchronizer.class);

    private static final List<Target> TARGETS = List.of(
            new Target("payments", "payment_method", PaymentMethod.class),
            new Target("payments", "payment_status", PaymentStatus.class),
            new Target("audit_logs", "action_type", AuditActionType.class),
            new Target("facility_payment_methods", "payment_method", PaymentMethod.class),
            new Target("parking_features", "category", FeatureCategory.class),
            new Target("parking_features", "status", FeatureStatus.class),
            new Target("feature_locations", "status", FeatureLocationStatus.class)
    );

    private final JdbcTemplate jdbcTemplate;

    public EnumCheckConstraintSynchronizer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (Target target : TARGETS) {
            try {
                sync(target);
            } catch (RuntimeException exception) {
                log.warn("Could not synchronise check constraint for {}.{}: {}", target.table, target.column, exception.getMessage());
            }
        }
    }

    private void sync(Target target) {
        Integer columnExists = jdbcTemplate.queryForObject("""
                select count(*) from information_schema.columns
                where table_schema = current_schema() and table_name = ? and column_name = ?
                """, Integer.class, target.table, target.column);
        if (columnExists == null || columnExists == 0) return;
        String name = target.table + "_" + target.column + "_check";
        List<String> definitions = jdbcTemplate.queryForList("""
                select pg_get_constraintdef(c.oid) from pg_constraint c
                join pg_class t on t.oid = c.conrelid join pg_namespace n on n.oid = t.relnamespace
                where n.nspname = current_schema() and t.relname = ? and c.conname = ?
                """, String.class, target.table, name);
        List<String> values = Arrays.stream(target.type.getEnumConstants()).map(Enum::name).toList();
        if (!definitions.isEmpty() && values.stream().allMatch(value -> definitions.get(0).contains("'" + value + "'"))) return;
        String allowed = values.stream().map(value -> "'" + value + "'").collect(Collectors.joining(", "));
        jdbcTemplate.execute("alter table " + target.table + " drop constraint if exists " + name);
        jdbcTemplate.execute("alter table " + target.table + " add constraint " + name + " check (" + target.column + " in (" + allowed + "))");
        log.info("Updated check constraint {} to allow {}", name, values);
    }

    private record Target(String table, String column, Class<? extends Enum<?>> type) {
    }
}
