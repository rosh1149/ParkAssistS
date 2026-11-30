package com.parkassist.auth.config;

import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.FacilityType;
import com.parkassist.facility.repository.FacilityRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Component
@Profile("dev")
@org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 10)
public class DemoAccountInitializer implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(DemoAccountInitializer.class);
    private static final String DEMO_FACILITY_NAME = "ParkAssist Demo Facility";
    private static final List<DemoAccount> DEMO_ACCOUNTS = List.of(
            new DemoAccount("admin", "Password@123", UserRole.ADMIN, "Demo Admin", null),
            new DemoAccount("entry_staff_001", "Staff@12345", UserRole.STAFF_ENTRY, "Demo Entry Staff", "Entry Gate"),
            new DemoAccount("exit_staff_001", "Staff@12345", UserRole.STAFF_EXIT, "Demo Exit Staff", "Exit Gate")
    );

    private final FacilityRepository facilityRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoAccountInitializer(FacilityRepository facilityRepository, UserRepository userRepository,
                                  PasswordEncoder passwordEncoder) {
        this.facilityRepository = facilityRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Map<String, User> existingUsers = new LinkedHashMap<>();
        for (DemoAccount account : DEMO_ACCOUNTS) {
            userRepository.findByUsername(account.username())
                    .ifPresent(user -> existingUsers.put(account.username(), user));
        }

        Facility facility;
        if (existingUsers.isEmpty()) {
            facility = facilityRepository.save(new Facility(DEMO_FACILITY_NAME, FacilityType.OTHER, null, 120));
        } else {
            User existingUser = existingUsers.values().iterator().next();
            facility = existingUser.getFacility();
            if (!isCompatibleDemoData(existingUsers, facility)) {
                logger.warn("Skipping demo account setup because one or more preset usernames already belong to non-demo accounts.");
                return;
            }
        }

        int createdCount = 0;
        for (DemoAccount account : DEMO_ACCOUNTS) {
            if (existingUsers.containsKey(account.username())) continue;
            userRepository.save(new User(facility, account.username(), passwordEncoder.encode(account.password()),
                    account.role(), account.name(), account.shiftZone()));
            createdCount++;
        }

        if (createdCount > 0) {
            logger.info("Created {} missing ParkAssist demo account(s) for the dev profile.", createdCount);
        } else {
            logger.info("ParkAssist demo accounts already exist; leaving existing accounts unchanged.");
        }
    }

    private boolean isCompatibleDemoData(Map<String, User> existingUsers, Facility facility) {
        if (!DEMO_FACILITY_NAME.equals(facility.getName())) return false;
        Map<String, UserRole> expectedRoles = new LinkedHashMap<>();
        DEMO_ACCOUNTS.forEach(account -> expectedRoles.put(account.username(), account.role()));
        UUID facilityId = facility.getId();
        return existingUsers.entrySet().stream().allMatch(entry ->
                entry.getValue().getRole() == expectedRoles.get(entry.getKey())
                        && Objects.equals(entry.getValue().getFacility().getId(), facilityId));
    }

    private record DemoAccount(String username, String password, UserRole role, String name, String shiftZone) {
    }
}
