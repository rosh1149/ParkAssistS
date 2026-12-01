package com.parkassist.platform.service;

import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.platform.entity.AuditOutcome;
import com.parkassist.platform.entity.PlatformAuditAction;
import com.parkassist.platform.entity.PlatformSettings;
import com.parkassist.platform.repository.PlatformSettingsRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * One-time creation of the first platform administrator from operator-supplied credentials.
 *
 * <ul>
 *   <li>Runs under a row lock on the platform settings singleton, so concurrent instances cannot both create one.</li>
 *   <li>Does nothing once provisioning has completed, even if that account is later deactivated.</li>
 *   <li>Never modifies an existing account: a username that is already taken is refused.</li>
 *   <li>Credentials are never logged or returned.</li>
 * </ul>
 */
@Service
public class SuperAdminBootstrapService {
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9._-]{3,100}$");

    private final PlatformSettingsRepository settingsRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PlatformAuditService auditService;

    public SuperAdminBootstrapService(PlatformSettingsRepository settingsRepository, UserRepository userRepository,
                                      PasswordEncoder passwordEncoder, PlatformAuditService auditService) {
        this.settingsRepository = settingsRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    public enum Outcome { CREATED, ALREADY_PROVISIONED, USERNAME_TAKEN, INVALID_USERNAME, WEAK_PASSWORD }

    @Transactional
    public Outcome provision(String username, String password, String name) {
        PlatformSettings settings = settingsRepository.findSingletonForUpdate()
                .orElseGet(() -> settingsRepository.saveAndFlush(new PlatformSettings(PlatformSettings.SINGLETON_ID)));
        if (settings.getSuperAdminBootstrappedAt() != null || userRepository.existsByRole(UserRole.SUPER_ADMIN)) {
            settings.markSuperAdminBootstrapped();
            return Outcome.ALREADY_PROVISIONED;
        }
        String cleanUsername = username == null ? "" : username.trim();
        if (!USERNAME.matcher(cleanUsername).matches()) return Outcome.INVALID_USERNAME;
        if (passwordProblem(password) != null) return Outcome.WEAK_PASSWORD;
        if (userRepository.existsByUsernameIgnoreCase(cleanUsername)) return Outcome.USERNAME_TAKEN;
        String displayName = name == null || name.isBlank() ? "Platform Administrator" : name.trim();
        User admin = userRepository.saveAndFlush(User.platformAdministrator(cleanUsername, passwordEncoder.encode(password),
                displayName.length() > 150 ? displayName.substring(0, 150) : displayName));
        settings.markSuperAdminBootstrapped();
        auditService.record(PlatformAuditService.Actor.system(), PlatformAuditAction.SUPER_ADMIN_BOOTSTRAPPED, "USER",
                admin.getId(), null, AuditOutcome.SUCCESS, Map.of("username", admin.getUsername()));
        return Outcome.CREATED;
    }

    @Transactional(readOnly = true)
    public boolean isProvisioned() {
        return userRepository.existsByRole(UserRole.SUPER_ADMIN);
    }

    /** Platform administrator password policy: 12+ characters with upper and lower case letters, a digit and a symbol. */
    public static String passwordProblem(String password) {
        if (password == null || password.length() < 12 || password.length() > 100) return "Use 12 to 100 characters.";
        if (!password.matches(".*[a-z].*") || !password.matches(".*[A-Z].*")) return "Include upper and lower case letters.";
        if (!password.matches(".*\\d.*")) return "Include at least one digit.";
        if (!password.matches(".*[^A-Za-z0-9].*")) return "Include at least one symbol.";
        return null;
    }
}
