package com.parkassist.platform.service;

import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.FacilityStatus;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.platform.dto.PlatformDtos.PublicFacility;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Customer-facing discovery of open facilities. Exposes no administrative, staff or payment data. */
@Service
public class PublicFacilityService {
    private final FacilityRepository facilityRepository;
    private final PlatformStatsQueries stats;

    public PublicFacilityService(FacilityRepository facilityRepository, PlatformStatsQueries stats) {
        this.facilityRepository = facilityRepository;
        this.stats = stats;
    }

    @Transactional(readOnly = true)
    public List<PublicFacility> list(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Facility> facilities = facilityRepository.findAll(Sort.by("name")).stream()
                .filter(f -> f.getStatus() == FacilityStatus.ACTIVE)
                .filter(f -> q.isEmpty() || contains(f.getName(), q) || contains(f.getCity(), q) || contains(f.getState(), q) || contains(f.getAddress(), q))
                .toList();
        Map<UUID, PlatformStatsQueries.Occupancy> occupancy = stats.occupancy(facilities.stream().map(Facility::getId).toList());
        return facilities.stream().map(f -> {
            PlatformStatsQueries.Occupancy o = occupancy.get(f.getId());
            return new PublicFacility(f.getId(), f.getCode(), f.getName(), f.getFacilityType(), f.getAddress(), f.getCity(), f.getState(),
                    f.getOperatingHours(), f.getDescription(), o == null ? 0 : o.capacity(), o == null ? 0 : o.available());
        }).toList();
    }

    private static boolean contains(String value, String q) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(q);
    }
}
