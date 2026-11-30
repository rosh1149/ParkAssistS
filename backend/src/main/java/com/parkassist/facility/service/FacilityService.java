package com.parkassist.facility.service;

import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.dto.FacilityResponse;
import com.parkassist.facility.dto.UpdateFacilityRequest;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class FacilityService {

    private final FacilityRepository facilityRepository;

    public FacilityService(FacilityRepository facilityRepository) {
        this.facilityRepository = facilityRepository;
    }

    @Transactional(readOnly = true)
    public FacilityResponse getFacility(UUID facilityId) {
        return response(findFacility(facilityId));
    }

    @Transactional
    public FacilityResponse updateFacility(UUID facilityId, UpdateFacilityRequest request) {
        Facility facility = findFacility(facilityId);
        facility.setName(request.name());
        facility.setAddress(request.address());
        if (request.holdTimeoutSeconds() != null) {
            facility.setHoldTimeoutSeconds(request.holdTimeoutSeconds());
        }
        return response(facility);
    }

    private Facility findFacility(UUID facilityId) {
        return facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
    }

    private FacilityResponse response(Facility facility) {
        return new FacilityResponse(facility.getId(), facility.getName(), facility.getFacilityType(),
                facility.getAddress(), facility.getHoldTimeoutSeconds(), facility.getCreatedAt());
    }
}
