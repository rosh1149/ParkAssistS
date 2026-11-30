package com.parkassist.platform.repository;

import com.parkassist.platform.entity.PlatformSettings;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface PlatformSettingsRepository extends JpaRepository<PlatformSettings, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from PlatformSettings s where s.id = 1")
    Optional<PlatformSettings> findSingletonForUpdate();
}
