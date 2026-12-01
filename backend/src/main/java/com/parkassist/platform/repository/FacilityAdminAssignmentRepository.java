package com.parkassist.platform.repository;

import com.parkassist.platform.entity.FacilityAdminAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface FacilityAdminAssignmentRepository extends JpaRepository<FacilityAdminAssignment, UUID> {
    boolean existsByUserIdAndFacilityId(UUID userId, UUID facilityId);

    @Query("select a from FacilityAdminAssignment a join fetch a.facility where a.user.id = :userId order by a.assignedAt")
    List<FacilityAdminAssignment> findAllByUserIdFetched(@Param("userId") UUID userId);

    @Query("select a from FacilityAdminAssignment a join fetch a.user where a.facility.id = :facilityId order by a.assignedAt")
    List<FacilityAdminAssignment> findAllByFacilityIdFetched(@Param("facilityId") UUID facilityId);

    @Query("select a from FacilityAdminAssignment a join fetch a.user join fetch a.facility where a.facility.id in :facilityIds")
    List<FacilityAdminAssignment> findAllByFacilityIdIn(@Param("facilityIds") Collection<UUID> facilityIds);

    @Query("select a from FacilityAdminAssignment a join fetch a.facility where a.user.id in :userIds")
    List<FacilityAdminAssignment> findAllByUserIdIn(@Param("userIds") Collection<UUID> userIds);
}
