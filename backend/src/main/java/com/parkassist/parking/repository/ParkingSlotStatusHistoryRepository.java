package com.parkassist.parking.repository;

import com.parkassist.parking.entity.ParkingSlotStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ParkingSlotStatusHistoryRepository extends JpaRepository<ParkingSlotStatusHistory, UUID> {

    List<ParkingSlotStatusHistory> findAllBySlotIdOrderByChangedAtDesc(UUID slotId);

    void deleteAllBySlotId(UUID slotId);
}
