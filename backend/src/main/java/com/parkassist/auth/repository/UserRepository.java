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
}