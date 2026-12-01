package com.parkassist.auth.repository;

import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByRole(UserRole role);

    List<User> findAllByFacilityId(UUID facilityId);

    Optional<User> findByIdAndFacilityId(UUID id, UUID facilityId);

    List<User> findAllByRole(com.parkassist.auth.entity.UserRole role);

    long countByRole(com.parkassist.auth.entity.UserRole role);

    long countByRoleAndActiveTrue(com.parkassist.auth.entity.UserRole role);

    boolean existsByUsernameIgnoreCase(String username);

    @org.springframework.data.jpa.repository.Query("select u from User u left join fetch u.facility where u.id = :id")
    Optional<User> findByIdWithFacility(@org.springframework.data.repository.query.Param("id") UUID id);
}
