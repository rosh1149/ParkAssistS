package com.parkassist.facility.repository;

import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.FacilityStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface FacilityRepository extends JpaRepository<Facility, UUID>, JpaSpecificationExecutor<Facility> {

    @Query(value = "select nextval('facility_code_seq')", nativeQuery = true)
    long nextFacilityCodeNumber();

    @Query("select count(f) from Facility f where f.status = :status or (f.status is null and :status = com.parkassist.facility.entity.FacilityStatus.ACTIVE)")
    long countByEffectiveStatus(@Param("status") FacilityStatus status);

    /** Facilities with the same name in the same city (pass "" for no city). */
    @Query("select f.id from Facility f where lower(f.name) = lower(:name) and lower(coalesce(f.city, '')) = lower(:city)")
    List<UUID> findIdsByNameAndCity(@Param("name") String name, @Param("city") String city);

    @Query("select f.createdAt from Facility f where f.createdAt >= :from")
    List<Instant> createdSince(@Param("from") Instant from);

    @Query("select distinct f.city from Facility f where f.city is not null order by f.city")
    List<String> distinctCities();

    @Query("select distinct f.state from Facility f where f.state is not null order by f.state")
    List<String> distinctStates();
}
