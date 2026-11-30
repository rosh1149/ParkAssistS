package com.parkassist.auth.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!local-recovery")
public class AdminBootstrapStateInitializer implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    public AdminBootstrapStateInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.update("""
                INSERT INTO admin_bootstrap_state (id, completed_at)
                SELECT 1, CASE WHEN EXISTS (SELECT 1 FROM users WHERE role = 'ADMIN')
                               THEN CURRENT_TIMESTAMP ELSE NULL END
                ON CONFLICT (id) DO NOTHING
                """);
    }
}
