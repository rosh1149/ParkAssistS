package com.parkassist.platform.service;

import com.parkassist.auth.entity.User;
import com.parkassist.facility.entity.Facility;
import com.parkassist.platform.entity.AuditOutcome;
import com.parkassist.platform.entity.PlatformAuditAction;
import com.parkassist.platform.entity.PlatformAuditLog;
import com.parkassist.platform.repository.PlatformAuditLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Writes the platform audit trail. Detail values whose keys look sensitive (passwords, tokens, secrets, codes,
 * account numbers) are dropped before storage, so callers cannot leak them by accident.
 */
@Service
public class PlatformAuditService {
    private static final Set<String> SENSITIVE = Set.of("password", "token", "secret", "code", "account", "hash", "otp", "mfa");

    private final PlatformAuditLogRepository repository;

    public PlatformAuditService(PlatformAuditLogRepository repository) {
        this.repository = repository;
    }

    public record Actor(UUID userId, String username, com.parkassist.auth.entity.UserRole role) {
        public static Actor of(User user) {
            return user == null ? system() : new Actor(user.getId(), user.getUsername(), user.getRole());
        }

        public static Actor system() {
            return new Actor(null, "system", null);
        }

        public static Actor anonymous(String username) {
            return new Actor(null, username, null);
        }
    }

    /** Records within the caller's transaction: committed only if the action itself commits. */
    @Transactional(propagation = Propagation.REQUIRED)
    public void record(Actor actor, PlatformAuditAction action, String entityType, Object entityId, Facility facility,
                       AuditOutcome outcome, Map<String, ?> details) {
        repository.save(build(actor, action, entityType, entityId, facility, outcome, details));
    }

    /** Records in its own transaction: kept even when the surrounding operation fails or is rejected. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordIndependently(Actor actor, PlatformAuditAction action, String entityType, Object entityId,
                                    Facility facility, AuditOutcome outcome, Map<String, ?> details) {
        repository.save(build(actor, action, entityType, entityId, facility, outcome, details));
    }

    private PlatformAuditLog build(Actor actor, PlatformAuditAction action, String entityType, Object entityId, Facility facility,
                                   AuditOutcome outcome, Map<String, ?> details) {
        return new PlatformAuditLog(actor.userId(), truncate(actor.username(), 100), actor.role(), action, entityType,
                entityId == null ? null : truncate(entityId.toString(), 64),
                facility == null ? null : facility.getId(), facility == null ? null : truncate(facility.getName(), 150),
                outcome, format(details), clientAddress());
    }

    static String format(Map<String, ?> details) {
        if (details == null || details.isEmpty()) return null;
        Map<String, Object> safe = new LinkedHashMap<>();
        details.forEach((key, value) -> {
            String lower = key.toLowerCase(Locale.ROOT);
            if (SENSITIVE.stream().anyMatch(lower::contains)) return;
            if (value != null) safe.put(key, value);
        });
        String text = safe.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining("; "));
        return truncate(text, 2000);
    }

    private static String clientAddress() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            return truncate(request.getRemoteAddr(), 64);
        }
        return null;
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }
}
