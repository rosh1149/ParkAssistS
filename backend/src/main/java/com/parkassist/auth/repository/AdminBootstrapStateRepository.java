package com.parkassist.auth.repository;

import com.parkassist.auth.entity.AdminBootstrapState;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface AdminBootstrapStateRepository extends JpaRepository<AdminBootstrapState, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select state from AdminBootstrapState state where state.id = 1")
    Optional<AdminBootstrapState> findSingletonForUpdate();
}
