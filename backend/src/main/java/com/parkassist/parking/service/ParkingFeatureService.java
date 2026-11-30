package com.parkassist.parking.service;

import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.parking.dto.ParkingFeatureRequest;
import com.parkassist.parking.dto.ParkingFeatureResponse;
import com.parkassist.parking.entity.ParkingFeature;
import com.parkassist.parking.repository.ParkingFeatureRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ParkingFeatureService {

    private final ParkingFeatureRepository featureRepository;
    private final FacilityRepository facilityRepository;

    public ParkingFeatureService(ParkingFeatureRepository featureRepository, FacilityRepository facilityRepository) {
        this.featureRepository = featureRepository;
        this.facilityRepository = facilityRepository;
    }

    @Transactional
    public ParkingFeatureResponse create(UUID facilityId, ParkingFeatureRequest request) {
        if (featureRepository.existsByFacilityIdAndFeatureNameIgnoreCase(facilityId, request.featureName())) {
            throw new ConflictException("Feature already exists for this facility");
        }
        Facility facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        return response(featureRepository.save(new ParkingFeature(facility, request.featureName().trim())));
    }

    @Transactional(readOnly = true)
    public List<ParkingFeatureResponse> list(UUID facilityId) {
        return featureRepository.findAllByFacilityId(facilityId).stream().map(this::response).toList();
    }

    private ParkingFeatureResponse response(ParkingFeature feature) {
        return new ParkingFeatureResponse(feature.getId(), feature.getFeatureName());
    }
}
