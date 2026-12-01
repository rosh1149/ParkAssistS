package com.parkassist.platform.service;

import com.parkassist.platform.dto.PlatformDtos.AuditEntry;
import com.parkassist.platform.dto.PlatformDtos.PageResponse;
import com.parkassist.platform.entity.AuditOutcome;
import com.parkassist.platform.entity.PlatformAuditAction;
import com.parkassist.platform.entity.PlatformAuditLog;
import com.parkassist.platform.repository.PlatformAuditLogRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Read-only, filterable view of the platform audit trail. */
@Service
public class PlatformAuditQueryService {
    private final PlatformAuditLogRepository repository;

    public PlatformAuditQueryService(PlatformAuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditEntry> search(Instant from, Instant to, PlatformAuditAction action, String actor, UUID facilityId,
                                           AuditOutcome outcome, int page, int size) {
        Specification<PlatformAuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (from != null) predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            if (to != null) predicates.add(cb.lessThan(root.get("createdAt"), to));
            if (action != null) predicates.add(cb.equal(root.get("action"), action));
            if (actor != null && !actor.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("actorUsername")), "%" + actor.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (facilityId != null) predicates.add(cb.equal(root.get("facilityId"), facilityId));
            if (outcome != null) predicates.add(cb.equal(root.get("outcome"), outcome));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<PlatformAuditLog> result = repository.findAll(spec,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 5000)), Sort.by("createdAt").descending()));
        return new PageResponse<>(result.map(PlatformAuditQueryService::entry).getContent(), result.getTotalElements(),
                result.getNumber(), result.getSize());
    }

    public static AuditEntry entry(PlatformAuditLog log) {
        return new AuditEntry(log.getId(), log.getCreatedAt(), log.getActorUserId(), log.getActorUsername(), log.getActorRole(),
                log.getAction(), log.getEntityType(), log.getEntityId(), log.getFacilityId(), log.getFacilityName(), log.getOutcome(),
                log.getDetails(), log.getIpAddress());
    }
}
