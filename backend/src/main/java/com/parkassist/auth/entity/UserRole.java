package com.parkassist.auth.entity;

public enum UserRole {
    /** Platform-level administrator. Has no home facility and cannot operate facility consoles. */
    SUPER_ADMIN,
    /** Facility administrator for one or more assigned facilities. */
    ADMIN,
    STAFF_ENTRY,
    STAFF_EXIT;

    public boolean isFacilityScoped() {
        return this != SUPER_ADMIN;
    }
}
