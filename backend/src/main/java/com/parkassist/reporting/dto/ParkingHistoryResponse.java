package com.parkassist.reporting.dto;

import com.parkassist.parking.entity.ParkingSessionStatus;

import java.time.Instant;
import java.util.UUID;

public record ParkingHistoryResponse(UUID sessionId, String ticketNumber, String licensePlate, String areaName, String slotNumber, Instant entryTime, Instant exitTime, ParkingSessionStatus status) {
}
