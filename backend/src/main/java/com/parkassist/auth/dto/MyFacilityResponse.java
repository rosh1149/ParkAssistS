package com.parkassist.auth.dto;

import com.parkassist.facility.entity.FacilityStatus;

import java.util.UUID;

/** A facility the signed-in user may work in. */
public record MyFacilityResponse(UUID id, String code, String name, String city, FacilityStatus status, boolean home, boolean current) {
}
