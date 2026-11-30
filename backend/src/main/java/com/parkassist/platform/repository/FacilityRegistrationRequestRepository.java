package com.parkassist.platform.repository;

import com.parkassist.platform.entity.FacilityRegistrationRequest;
import com.parkassist.platform.entity.RegistrationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FacilityRegistrationRequestRepository extends JpaRepository<FacilityRegistrationRequest, UUID> {
    Page<FacilityRegistrationRequest> findAllByStatusOrderBySubmittedAtDesc(RegistrationStatus status, Pageable pageable);

    Page<FacilityRegistrationRequest> findAllByOrderBySubmittedAtDesc(Pageable pageable);

    long countByStatus(RegistrationStatus status);

    boolean existsByAdminUsernameIgnoreCaseAndStatus(String username, RegistrationStatus status);

    List<FacilityRegistrationRequest> findAllByFacilityIdOrderBySubmittedAtDesc(UUID facilityId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from FacilityRegistrationRequest r where r.id = :id")
    Optional<FacilityRegistrationRequest> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            select count(r) > 0 from FacilityRegistrationRequest r
            where r.status = com.parkassist.platform.entity.RegistrationStatus.PENDING
              and lower(r.facilityName) = lower(:name) and lower(coalesce(r.city, '')) = lower(:city)
            """)
    boolean existsPendingFacility(@Param("name") String name, @Param("city") String city);

    @Query("select r.submittedAt from FacilityRegistrationRequest r where r.submittedAt >= :from")
    List<java.time.Instant> submittedSince(@Param("from") java.time.Instant from);
}
