package com.parkassist;

import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;

/** Creates a platform administrator directly for tests that run inside a rolled-back transaction. */
public final class TestSuperAdmins {
    public static final String PASSWORD = "Platform#Admin2026";

    private TestSuperAdmins() {
    }

    public static User create(UserRepository users, PasswordEncoder encoder) {
        String username = "sa-" + UUID.randomUUID().toString().substring(0, 12);
        return users.saveAndFlush(User.platformAdministrator(username, encoder.encode(PASSWORD), "Platform Admin"));
    }
}
