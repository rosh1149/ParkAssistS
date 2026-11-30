package com.parkassist.demo;

import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/**
 * Runs the demo seeder at startup when the {@code demo-data} profile is active.
 *
 * <p>Target facility: {@code PARKASSIST_DEMO_FACILITY_ID} when set, otherwise the only facility in the database.
 * With several facilities and no explicit ID it does nothing, rather than guess.
 */
@Component
@Profile("demo-data")
@Order(Ordered.LOWEST_PRECEDENCE)
public class DemoDataInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final DemoDataService demoDataService;
    private final FacilityRepository facilityRepository;
    private final String facilityId;
    private final int days;
    private final String timezone;

    public DemoDataInitializer(DemoDataService demoDataService, FacilityRepository facilityRepository,
                               @Value("${app.demo-data.facility-id:}") String facilityId,
                               @Value("${app.demo-data.days:90}") int days,
                               @Value("${app.demo-data.timezone:Asia/Kolkata}") String timezone) {
        this.demoDataService = demoDataService;
        this.facilityRepository = facilityRepository;
        this.facilityId = facilityId;
        this.days = days;
        this.timezone = timezone;
    }

    @Override
    public void run(ApplicationArguments args) {
        UUID target;
        if (facilityId != null && !facilityId.isBlank()) {
            target = UUID.fromString(facilityId.trim());
        } else {
            List<Facility> facilities = facilityRepository.findAll();
            if (facilities.size() != 1) {
                log.warn("Demo data not added: found {} facilities. Set PARKASSIST_DEMO_FACILITY_ID to choose one.", facilities.size());
                return;
            }
            target = facilities.get(0).getId();
        }
        int safeDays = Math.max(7, Math.min(days, 365));
        DemoDataService.Result result = demoDataService.seed(target, safeDays, 20261201L, ZoneId.of(timezone));
        log.info("Demo data: {}", result.message());
    }
}
