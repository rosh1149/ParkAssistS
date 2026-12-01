package com.parkassist.parking.service;

import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.common.util.LicensePlates;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.parking.dto.CreateVehicleRequest;
import com.parkassist.parking.dto.VehicleResponse;
import com.parkassist.parking.entity.Vehicle;
import com.parkassist.parking.repository.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class VehicleService {
    private final VehicleRepository vehicleRepository;
    private final FacilityRepository facilityRepository;
    private final ActiveVehicleGuard activeVehicleGuard;

    public VehicleService(VehicleRepository vehicleRepository, FacilityRepository facilityRepository,
                          ActiveVehicleGuard activeVehicleGuard) {
        this.vehicleRepository = vehicleRepository;
        this.facilityRepository = facilityRepository;
        this.activeVehicleGuard = activeVehicleGuard;
    }

    /** Registers the arriving vehicle. Rejects invalid registration numbers and vehicles that are already parked. */
    @Transactional
    public VehicleResponse create(UUID facilityId, CreateVehicleRequest request) {
        var facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        String plate = LicensePlates.normalize(request.licensePlate());
        activeVehicleGuard.assertCanEnter(facilityId, plate, null);
        Vehicle vehicle = vehicleRepository.save(new Vehicle(facility, request.vehicleCategory(), request.electric(), plate));
        return new VehicleResponse(vehicle.getId(), vehicle.getCategory(), vehicle.isElectric(), vehicle.getLicensePlate());
    }
}
