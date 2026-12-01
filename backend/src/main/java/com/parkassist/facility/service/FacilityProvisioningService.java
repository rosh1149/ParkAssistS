package com.parkassist.facility.service;

import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.ConflictException;
import com.parkassist.common.exception.DuplicateUsernameException;
import com.parkassist.facility.dto.FacilityDetails;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.RegistrationSource;
import com.parkassist.facility.repository.FacilityRepository;
import com.parkassist.platform.entity.FacilityAdminAssignment;
import com.parkassist.platform.entity.RegistrationStatus;
import com.parkassist.platform.repository.FacilityAdminAssignmentRepository;
import com.parkassist.platform.repository.FacilityRegistrationRequestRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * The single place where facilities and facility administrator accounts are created, so every path (initial
 * setup, invitation, approval, Super Admin registration) assigns a facility code, records an explicit admin
 * assignment and applies the same duplicate checks.
 */
@Service
public class FacilityProvisioningService {
    private final FacilityRepository facilityRepository;
    private final UserRepository userRepository;
    private final FacilityAdminAssignmentRepository assignmentRepository;
    private final FacilityRegistrationRequestRepository requestRepository;

    public FacilityProvisioningService(FacilityRepository facilityRepository, UserRepository userRepository,
                                       FacilityAdminAssignmentRepository assignmentRepository,
                                       FacilityRegistrationRequestRepository requestRepository) {
        this.facilityRepository = facilityRepository;
        this.userRepository = userRepository;
        this.assignmentRepository = assignmentRepository;
        this.requestRepository = requestRepository;
    }

    /** Rejects a facility that duplicates an existing facility or pending request (same name in the same city). */
    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public void assertNotDuplicate(String name, String city, UUID excludeFacilityId, UUID excludeRequestId) {
        String cleanName = name.trim();
        String cleanCity = city == null ? "" : city.trim();
        boolean facilityExists = facilityRepository.findIdsByNameAndCity(cleanName, cleanCity).stream()
                .anyMatch(id -> !id.equals(excludeFacilityId));
        if (facilityExists) {
            throw new ConflictException("DUPLICATE_FACILITY", "A facility named '" + cleanName + "'"
                    + (cleanCity.isEmpty() ? "" : " in " + cleanCity) + " is already registered.");
        }
        if (excludeRequestId == null && requestRepository.existsPendingFacility(cleanName, cleanCity)) {
            throw new ConflictException("DUPLICATE_FACILITY", "A registration for '" + cleanName + "' is already waiting for approval.");
        }
    }

    /** Rejects a username already used by an account or by a pending registration. */
    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public void assertUsernameAvailable(String username, boolean includePendingRequests) {
        if (userRepository.existsByUsernameIgnoreCase(username.trim())) {
            throw new DuplicateUsernameException("Username is already registered");
        }
        if (includePendingRequests && requestRepository.existsByAdminUsernameIgnoreCaseAndStatus(username.trim(), RegistrationStatus.PENDING)) {
            throw new DuplicateUsernameException("Username is already requested by a pending registration");
        }
    }

    /** True once a platform administrator exists; from then on facilities are added only through the platform. */
    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public boolean platformAdministratorExists() {
        return userRepository.existsByRole(UserRole.SUPER_ADMIN);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Facility createFacility(FacilityDetails details, RegistrationSource source) {
        Facility facility = new Facility(details.name().trim(), details.facilityType(), clean(details.address()),
                details.holdTimeoutSeconds() == null ? 120 : details.holdTimeoutSeconds());
        apply(facility, details);
        facility.setRegistrationSource(source);
        facility.setCode(nextCode());
        return facilityRepository.save(facility);
    }

    /** Copies editable descriptive fields onto a facility. */
    public void apply(Facility facility, FacilityDetails details) {
        facility.setName(details.name().trim());
        facility.setFacilityType(details.facilityType());
        facility.setAddress(clean(details.address()));
        if (details.holdTimeoutSeconds() != null) facility.setHoldTimeoutSeconds(details.holdTimeoutSeconds());
        facility.setCity(clean(details.city()));
        facility.setState(clean(details.state()));
        facility.setPostalCode(clean(details.postalCode()));
        facility.setContactPhone(clean(details.contactPhone()));
        facility.setContactEmail(clean(details.contactEmail()));
        facility.setDeclaredCapacity(details.totalCapacity());
        facility.setFloorCount(details.floors());
        facility.setOperatingHours(clean(details.operatingHours()));
        facility.setDescription(clean(details.description()));
    }

    /** Creates a facility administrator whose home facility is {@code facility}, with an explicit assignment. */
    @Transactional(propagation = Propagation.MANDATORY)
    public User createFacilityAdmin(Facility facility, String name, String username, String passwordHash, User assignedBy) {
        User admin = new User(facility, username.trim(), passwordHash, UserRole.ADMIN, name.trim(), null);
        admin.setMfaEnabled(false);
        try {
            admin = userRepository.saveAndFlush(admin);
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateUsernameException("Username is already registered");
        }
        assign(admin, facility, assignedBy);
        return admin;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void assign(User admin, Facility facility, User assignedBy) {
        if (admin.getRole() != UserRole.ADMIN) throw new ConflictException("Only facility administrators can be assigned to facilities.");
        if (!assignmentRepository.existsByUserIdAndFacilityId(admin.getId(), facility.getId())) {
            assignmentRepository.saveAndFlush(new FacilityAdminAssignment(admin, facility, assignedBy));
        }
    }

    private String nextCode() {
        return "FAC-" + String.format("%05d", facilityRepository.nextFacilityCodeNumber());
    }

    private static String clean(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
