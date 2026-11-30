package com.parkassist.parking.service;

import com.parkassist.audit.entity.AuditActionType;
import com.parkassist.audit.service.AuditService;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.BusinessRuleException;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.ResourceNotFoundException;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.parking.dto.FeatureLocationRequest;
import com.parkassist.parking.dto.ParkingFeatureRequest;
import com.parkassist.parking.dto.ParkingFeatureResponse;
import com.parkassist.parking.entity.FeatureCategory;
import com.parkassist.parking.entity.FeatureLocation;
import com.parkassist.parking.entity.FeatureLocationStatus;
import com.parkassist.parking.entity.FeatureStatus;
import com.parkassist.parking.entity.ParkingArea;
import com.parkassist.parking.entity.ParkingFeature;
import com.parkassist.parking.repository.ParkingAreaRepository;
import com.parkassist.parking.repository.ParkingFeatureRepository;
import com.parkassist.parking.repository.ParkingRequirementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Facility features (EV charging, accessible bays, cameras, ...) with one or more physical locations each.
 * Category-specific attributes are validated here and stored as JSON.
 */
@Service
public class ParkingFeatureService {
    public static final Set<String> EV_CONNECTORS = Set.of("TYPE_2", "CCS2", "CHADEMO", "BHARAT_AC001", "BHARAT_DC001", "GB_T", "TYPE_1");
    private static final int MAX_ATTRIBUTES = 12;
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() { };

    private final ParkingFeatureRepository featureRepository;
    private final ParkingAreaRepository areaRepository;
    private final ParkingRequirementRepository requirementRepository;
    private final FacilityRepository facilityRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public ParkingFeatureService(ParkingFeatureRepository featureRepository, ParkingAreaRepository areaRepository,
                                 ParkingRequirementRepository requirementRepository, FacilityRepository facilityRepository,
                                 UserRepository userRepository, AuditService auditService, ObjectMapper objectMapper) {
        this.featureRepository = featureRepository;
        this.areaRepository = areaRepository;
        this.requirementRepository = requirementRepository;
        this.facilityRepository = facilityRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    /** Backwards-compatible create without an acting user (no audit). */
    @Transactional
    public ParkingFeatureResponse create(UUID facilityId, ParkingFeatureRequest request) {
        return create(facilityId, null, request);
    }

    @Transactional
    public ParkingFeatureResponse create(UUID facilityId, UUID userId, ParkingFeatureRequest request) {
        String name = request.featureName().trim();
        if (featureRepository.existsByFacilityIdAndFeatureNameIgnoreCase(facilityId, name)) {
            throw new ConflictException("Feature already exists for this facility");
        }
        Facility facility = facilityRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility not found"));
        ParkingFeature feature = new ParkingFeature(facility, name);
        apply(facilityId, feature, request);
        ParkingFeature saved = featureRepository.saveAndFlush(feature);
        audit(facility, userId, AuditActionType.FEATURE_CREATED, "Feature '" + name + "' created with "
                + saved.getLocations().size() + " location(s)");
        return response(saved);
    }

    @Transactional
    public ParkingFeatureResponse update(UUID facilityId, UUID userId, UUID featureId, ParkingFeatureRequest request) {
        ParkingFeature feature = featureRepository.findByIdAndFacilityId(featureId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Feature not found"));
        String name = request.featureName().trim();
        if (featureRepository.existsByFacilityIdAndFeatureNameIgnoreCaseAndIdNot(facilityId, name, featureId)) {
            throw new ConflictException("Another feature already uses the name '" + name + "'");
        }
        apply(facilityId, feature, request);
        ParkingFeature saved = featureRepository.saveAndFlush(feature);
        audit(feature.getFacility(), userId, AuditActionType.FEATURE_UPDATED, "Feature '" + name + "' updated ("
                + saved.getStatus() + ", " + saved.getLocations().size() + " location(s))");
        return response(saved);
    }

    @Transactional
    public void delete(UUID facilityId, UUID userId, UUID featureId) {
        ParkingFeature feature = featureRepository.findByIdAndFacilityId(featureId, facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Feature not found"));
        if (requirementRepository.existsByRequestedFeatureId(featureId)) {
            throw new ConflictException("FEATURE_IN_USE", "'" + feature.getFeatureName()
                    + "' is referenced by past parking requests, so it cannot be deleted. Set its status to Inactive instead.");
        }
        featureRepository.detachFromAreas(featureId);
        featureRepository.detachFromSlots(featureId);
        String name = feature.getFeatureName();
        Facility facility = feature.getFacility();
        featureRepository.delete(feature);
        featureRepository.flush();
        audit(facility, userId, AuditActionType.FEATURE_DELETED, "Feature '" + name + "' deleted");
    }

    @Transactional(readOnly = true)
    public List<ParkingFeatureResponse> list(UUID facilityId) {
        return featureRepository.findAllByFacilityId(facilityId).stream()
                .sorted(Comparator.comparing(ParkingFeature::getFeatureName, String.CASE_INSENSITIVE_ORDER))
                .map(this::response).toList();
    }

    /** Positions of a feature's usable points, those in the given area first. Used on entry tickets. */
    @Transactional(readOnly = true)
    public List<String> directions(UUID featureId, UUID areaId) {
        return featureRepository.findById(featureId).map(feature -> feature.getLocations().stream()
                        .filter(location -> location.getStatus() != FeatureLocationStatus.OUT_OF_SERVICE)
                        .sorted(Comparator.comparing((FeatureLocation location) ->
                                location.getArea() != null && Objects.equals(location.getArea().getId(), areaId) ? 0 : 1))
                        .limit(4)
                        .map(FeatureLocation::describePosition)
                        .filter(text -> !text.isBlank())
                        .toList())
                .orElse(List.of());
    }

    private void apply(UUID facilityId, ParkingFeature feature, ParkingFeatureRequest request) {
        FeatureCategory category = request.category() == null ? FeatureCategory.OTHER : request.category();
        FeatureStatus status = request.status() == null ? FeatureStatus.ACTIVE : request.status();
        Map<String, Object> attributes = cleanAttributes(request.attributes(), "Feature");
        feature.configure(request.featureName().trim(), category, blankToNull(request.description()), status, toJson(attributes));

        List<FeatureLocationRequest> requested = request.locations() == null ? List.of() : request.locations();
        List<FeatureLocation> existing = feature.getLocations();
        existing.clear();
        Set<String> identifiers = new java.util.HashSet<>();
        int order = 0;
        for (FeatureLocationRequest item : requested) {
            String identifier = blankToNull(item.identifier());
            if (identifier != null && !identifiers.add(identifier.toUpperCase())) {
                throw new BusinessRuleException("DUPLICATE_LOCATION", "Location identifier '" + identifier + "' is used twice.");
            }
            ParkingArea area = item.areaId() == null ? null : areaRepository.findByIdAndFacilityId(item.areaId(), facilityId)
                    .orElseThrow(() -> new ResourceNotFoundException("Parking area not found for location " + (identifier == null ? "" : identifier)));
            if (area == null && blankToNull(item.floorLevel()) == null && blankToNull(item.zone()) == null
                    && blankToNull(item.slotReference()) == null && blankToNull(item.description()) == null) {
                throw new BusinessRuleException("LOCATION_REQUIRED", "Each location needs at least an area, floor, zone, slot reference or description.");
            }
            Map<String, Object> locationAttributes = cleanAttributes(item.attributes(), "Location");
            validateCategoryAttributes(category, locationAttributes, identifier);
            FeatureLocation location = new FeatureLocation(feature);
            location.configure(area, identifier, blankToNull(item.floorLevel()), blankToNull(item.zone()),
                    blankToNull(item.slotReference()), blankToNull(item.description()), item.status(),
                    toJson(locationAttributes), order++);
            existing.add(location);
        }
        if (category == FeatureCategory.EV_CHARGING && status == FeatureStatus.ACTIVE && existing.isEmpty()) {
            throw new BusinessRuleException("LOCATION_REQUIRED", "Add at least one charging point location for an active EV charging feature.");
        }
    }

    private void validateCategoryAttributes(FeatureCategory category, Map<String, Object> attributes, String identifier) {
        String label = identifier == null ? "this location" : identifier;
        switch (category) {
            case EV_CHARGING -> {
                Object connector = attributes.get("connectorType");
                if (connector == null || !EV_CONNECTORS.contains(connector.toString())) {
                    throw new BusinessRuleException("INVALID_FEATURE_ATTRIBUTES", "Choose a connector type for charging point " + label + ".");
                }
                Double power = number(attributes.get("powerKw"));
                if (power == null || power <= 0 || power > 400) {
                    throw new BusinessRuleException("INVALID_FEATURE_ATTRIBUTES", "Power for charging point " + label + " must be between 0 and 400 kW.");
                }
                if (identifier == null) {
                    throw new BusinessRuleException("INVALID_FEATURE_ATTRIBUTES", "Each charging point needs an identifier (e.g. EV-01).");
                }
            }
            case COVERED_PARKING -> {
                Double clearance = number(attributes.get("clearanceHeightM"));
                if (attributes.containsKey("clearanceHeightM") && (clearance == null || clearance < 1 || clearance > 10)) {
                    throw new BusinessRuleException("INVALID_FEATURE_ATTRIBUTES", "Clearance height must be between 1 and 10 metres.");
                }
            }
            case ACCESSIBLE_PARKING -> {
                Double spaces = number(attributes.get("spaces"));
                if (attributes.containsKey("spaces") && (spaces == null || spaces < 1 || spaces > 500)) {
                    throw new BusinessRuleException("INVALID_FEATURE_ATTRIBUTES", "Accessible spaces must be between 1 and 500.");
                }
            }
            default -> {
            }
        }
    }

    private Map<String, Object> cleanAttributes(Map<String, Object> raw, String owner) {
        Map<String, Object> clean = new LinkedHashMap<>();
        if (raw == null) return clean;
        if (raw.size() > MAX_ATTRIBUTES) throw new BusinessRuleException("INVALID_FEATURE_ATTRIBUTES", owner + " can have at most " + MAX_ATTRIBUTES + " attributes.");
        raw.forEach((key, value) -> {
            if (key == null || !key.matches("^[A-Za-z][A-Za-z0-9_]{0,39}$")) {
                throw new BusinessRuleException("INVALID_FEATURE_ATTRIBUTES", "Invalid attribute name: " + key);
            }
            if (value == null || (value instanceof String text && text.isBlank())) return;
            if (value instanceof String text) {
                if (text.length() > 120) throw new BusinessRuleException("INVALID_FEATURE_ATTRIBUTES", "Attribute '" + key + "' is too long.");
                clean.put(key, text.trim());
            } else if (value instanceof Number || value instanceof Boolean) {
                clean.put(key, value);
            } else {
                throw new BusinessRuleException("INVALID_FEATURE_ATTRIBUTES", "Attribute '" + key + "' must be text, a number or yes/no.");
            }
        });
        return clean;
    }

    private static Double number(Object value) {
        if (value instanceof Number number) return number.doubleValue();
        if (value instanceof String text) {
            try {
                return Double.parseDouble(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String toJson(Map<String, Object> attributes) {
        return attributes.isEmpty() ? null : objectMapper.writeValueAsString(attributes);
    }

    private Map<String, Object> fromJson(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return objectMapper.readValue(json, MAP);
        } catch (RuntimeException exception) {
            return Map.of();
        }
    }

    private void audit(Facility facility, UUID userId, AuditActionType type, String notes) {
        if (userId == null) return;
        User actor = userRepository.findByIdAndFacilityId(userId, facility.getId()).orElse(null);
        if (actor != null) auditService.record(facility, actor, type, null, null, notes);
    }

    private ParkingFeatureResponse response(ParkingFeature feature) {
        List<ParkingFeatureResponse.Location> locations = new ArrayList<>();
        for (FeatureLocation location : feature.getLocations()) {
            locations.add(new ParkingFeatureResponse.Location(location.getId(), location.getIdentifier(),
                    location.getArea() == null ? null : location.getArea().getId(),
                    location.getArea() == null ? null : location.getArea().getName(),
                    location.getFloorLevel(), location.getZone(), location.getSlotReference(), location.getDescription(),
                    location.getStatus(), fromJson(location.getAttributesJson()), location.describePosition()));
        }
        long available = feature.getLocations().stream().filter(location -> location.getStatus() == FeatureLocationStatus.AVAILABLE).count();
        return new ParkingFeatureResponse(feature.getId(), feature.getFeatureName(), feature.getCategory(),
                feature.getDescription(), feature.getStatus(), fromJson(feature.getAttributesJson()), locations,
                available, feature.getUpdatedAt());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
