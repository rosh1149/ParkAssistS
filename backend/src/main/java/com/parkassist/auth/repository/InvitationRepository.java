package com.parkassist.auth.repository;

import com.parkassist.auth.entity.Invitation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {
    Optional<Invitation> findByCode(String code);

    /** Locks the invitation row so concurrent registrations cannot exceed its usage limit. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invitation i where i.code = :code")
    Optional<Invitation> findByCodeForUpdate(@Param("code") String code);

    Page<Invitation> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
