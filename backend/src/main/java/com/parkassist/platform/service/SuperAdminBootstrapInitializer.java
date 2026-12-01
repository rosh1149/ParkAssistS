package com.parkassist.platform.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Provisions the first Super Admin at startup from PARKASSIST_SUPER_ADMIN_USERNAME / _PASSWORD / _NAME.
 * Safe to leave configured: once an account exists, it only logs a reminder to remove the password.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class SuperAdminBootstrapInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(SuperAdminBootstrapInitializer.class);

    private final SuperAdminBootstrapService service;
    private final String username;
    private final String password;
    private final String name;

    public SuperAdminBootstrapInitializer(SuperAdminBootstrapService service,
                                          @Value("${app.super-admin.bootstrap.username:}") String username,
                                          @Value("${app.super-admin.bootstrap.password:}") String password,
                                          @Value("${app.super-admin.bootstrap.name:}") String name) {
        this.service = service;
        this.username = username;
        this.password = password;
        this.name = name;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean configured = !username.isBlank() && !password.isBlank();
        if (!configured) {
            if (!service.isProvisioned()) {
                log.info("No Super Admin account exists yet. Set PARKASSIST_SUPER_ADMIN_USERNAME and PARKASSIST_SUPER_ADMIN_PASSWORD, then restart once to create it.");
            }
            return;
        }
        switch (service.provision(username, password, name)) {
            case CREATED -> log.info("Super Admin account '{}' created. Remove PARKASSIST_SUPER_ADMIN_PASSWORD from the environment now.", username.trim());
            case ALREADY_PROVISIONED -> log.warn("Super Admin is already provisioned; bootstrap credentials were ignored. Remove PARKASSIST_SUPER_ADMIN_PASSWORD from the environment.");
            case USERNAME_TAKEN -> log.error("Super Admin not created: the username is already used by another account. Choose a different PARKASSIST_SUPER_ADMIN_USERNAME.");
            case INVALID_USERNAME -> log.error("Super Admin not created: the username must be 3-100 letters, digits, dots, hyphens or underscores.");
            case WEAK_PASSWORD -> log.error("Super Admin not created: the password must be 12-100 characters with upper and lower case letters, a digit and a symbol.");
        }
    }
}
