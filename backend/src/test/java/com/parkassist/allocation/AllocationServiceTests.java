package com.parkassist.allocation;

import com.parkassist.allocation.dto.AllocationRequest;
import com.parkassist.allocation.dto.AllocationResponse;
import com.parkassist.allocation.service.AllocationService;
import com.parkassist.parking.entity.ParkingArea;
import com.parkassist.parking.entity.ParkingAreaType;
import com.parkassist.parking.entity.ParkingFeature;
import com.parkassist.parking.entity.ParkingSlot;
import com.parkassist.parking.entity.RequirementPreference;
import com.parkassist.parking.entity.VehicleCategory;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingFeatureRepository;
import com.parkassist.parking.repository.ParkingSlotRepository;
import com.parkassist.pricing.service.PricingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AllocationServiceTests {

    @Mock private ParkingAreaRepository areaRepository;
    @Mock private ParkingSlotRepository slotRepository;
    @Mock private ParkingFeatureRepository featureRepository;
    @Mock private PricingService pricingService;

    private AllocationService allocationService;
    private final UUID facilityId = UUID.randomUUID();
    private final UUID featureId = UUID.randomUUID();
    private ParkingArea area;
    private ParkingSlot slot;

    @BeforeEach
    void setUp() {
        allocationService = new AllocationService(areaRepository, slotRepository, featureRepository, pricingService);
        area = new ParkingArea(null, "Level 1", ParkingAreaType.SLOT_BASED, null);
        area.setSupportedCategories(Set.of(VehicleCategory.FOUR_WHEELER));
        slot = new ParkingSlot(area, "A-1");
        when(areaRepository.findAllByFacilityId(facilityId)).thenReturn(List.of(area));
    }

    @Test
    void recommendsAvailableCompatibleSlot() {
        when(slotRepository.findAllByAreaFacilityIdAndAreaId(facilityId, area.getId())).thenReturn(List.of(slot));

        AllocationResponse response = allocationService.recommend(facilityId,
                new AllocationRequest(VehicleCategory.FOUR_WHEELER, false, RequirementPreference.ANY, null));

        assertEquals("A-1", response.recommendation().slotNumber());
    }

    @Test
    void doesNotRecommendIncompatibleSlot() {
        when(slotRepository.findAllByAreaFacilityIdAndAreaId(facilityId, area.getId())).thenReturn(List.of(slot));

        AllocationResponse response = allocationService.recommend(facilityId,
                new AllocationRequest(VehicleCategory.TWO_WHEELER, false, RequirementPreference.ANY, null));

        assertNull(response.recommendation());
        assertEquals("No compatible parking location is currently available.", response.message());
    }

    @Test
    void doesNotRecommendNonEvSlotForElectricVehicle() {
        slot.setSupportsEv(false);
        when(slotRepository.findAllByAreaFacilityIdAndAreaId(facilityId, area.getId())).thenReturn(List.of(slot));

        AllocationResponse response = allocationService.recommend(facilityId,
                new AllocationRequest(VehicleCategory.FOUR_WHEELER, true, RequirementPreference.ANY, null));

        assertNull(response.recommendation());
        assertEquals("No compatible parking location is currently available.", response.message());
    }

    @Test
    void prioritizesEvSlotWhenElectricVehicleArrives() {
        ParkingSlot regularSlot = new ParkingSlot(area, "A-1");
        regularSlot.setSupportsEv(false);

        ParkingSlot evSlot = new ParkingSlot(area, "A-2");
        evSlot.setSupportsEv(true);

        when(slotRepository.findAllByAreaFacilityIdAndAreaId(facilityId, area.getId())).thenReturn(List.of(regularSlot, evSlot));

        AllocationResponse response = allocationService.recommend(facilityId,
                new AllocationRequest(VehicleCategory.FOUR_WHEELER, true, RequirementPreference.ANY, null));

        assertNotNull(response.recommendation());
        assertEquals("A-2", response.recommendation().slotNumber());
    }

    @Test
    void returnsCompatibleAlternativeWhenRequestedFeatureIsUnavailable() {
        ParkingFeature feature = new ParkingFeature(null, "Elevator");
        when(featureRepository.findByIdAndFacilityId(featureId, facilityId)).thenReturn(Optional.of(feature));
        when(slotRepository.findAllByAreaFacilityIdAndAreaId(facilityId, area.getId())).thenReturn(List.of(slot));

        AllocationResponse response = allocationService.recommend(facilityId,
                new AllocationRequest(VehicleCategory.FOUR_WHEELER, false, RequirementPreference.FEATURE, featureId));

        assertNull(response.recommendation());
        assertEquals(1, response.alternatives().size());
    }
}
