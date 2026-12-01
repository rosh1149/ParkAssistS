package com.parkassist.facility.entity;

/** Operational state of a facility. Only ACTIVE facilities can be signed into or operated. */
public enum FacilityStatus {
    ACTIVE,
    SUSPENDED,
    DEACTIVATED
}
