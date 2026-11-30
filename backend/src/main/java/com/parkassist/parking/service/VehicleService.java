package com.parkassist.parking.service;

import com.parkassist.common.exception.ResourceNotFoundException;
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

    public VehicleService(VehicleRepository vehicleRepository, FacilityRepository facilityRepository) {
        this.vehicleRepository = vehicleRepository;
        this.facilityRepository = facilityRepository;
    }

    @Transactional
    public VehicleResponse create(UUID facilityId, CreateVehicleRequest request) {
        var facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        Vehicle vehicle = vehicleRepository.save(new Vehicle(facility, request.vehicleCategory(), request.electric(), request.licensePlate()));
        return new VehicleResponse(vehicle.getId(), vehicle.getCategory(), vehicle.isElectric(), vehicle.getLicensePlate());
    }
}
