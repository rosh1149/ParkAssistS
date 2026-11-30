package com.parkassist.auth.config;

import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.facility.entity.Facility;
import com.parkassist.facility.entity.FacilityType;
import com.parkassist.facility.repository.FacilityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DemoAccountInitializerTests {

    @Mock
    private FacilityRepository facilityRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private DemoAccountInitializer initializer;

    @BeforeEach
    void setUp() {
        initializer = new DemoAccountInitializer(facilityRepository, userRepository, passwordEncoder);
    }

    @Test
    void createsDemoFacilityAndPresetAccountsWhenNoneExist() throws Exception {
        when(userRepository.findByUsername(anyString())).thenReturn(Optional.empty());
        when(facilityRepository.save(any(Facility.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(passwordEncoder.encode(anyString())).thenAnswer(invocation -> "encoded:" + invocation.getArgument(0));

        initializer.run(new DefaultApplicationArguments());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository, times(3)).save(userCaptor.capture());
        Map<String, User> users = userCaptor.getAllValues().stream()
                .collect(Collectors.toMap(User::getUsername, user -> user));

        assertEquals(Set.of("admin", "entry_staff_001", "exit_staff_001"), users.keySet());
        assertEquals(UserRole.ADMIN, users.get("admin").getRole());
        assertEquals(UserRole.STAFF_ENTRY, users.get("entry_staff_001").getRole());
        assertEquals(UserRole.STAFF_EXIT, users.get("exit_staff_001").getRole());
        assertEquals("encoded:Password@123", users.get("admin").getPasswordHash());
        assertEquals("encoded:Staff@12345", users.get("entry_staff_001").getPasswordHash());
        verify(facilityRepository).save(any(Facility.class));
    }

    @Test
    void createsOnlyMissingAccountsInAnExistingDemoFacility() throws Exception {
        Facility facility = new Facility("ParkAssist Demo Facility", FacilityType.OTHER, null, 120);
        User existingAdmin = new User(facility, "admin", "existing-hash", UserRole.ADMIN, "Existing Admin", null);
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(existingAdmin));
        when(userRepository.findByUsername("entry_staff_001")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("exit_staff_001")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenAnswer(invocation -> "encoded:" + invocation.getArgument(0));

        initializer.run(new DefaultApplicationArguments());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository, times(2)).save(userCaptor.capture());
        Set<String> createdUsernames = userCaptor.getAllValues().stream()
                .map(User::getUsername)
                .collect(Collectors.toSet());

        assertEquals(Set.of("entry_staff_001", "exit_staff_001"), createdUsernames);
        assertEquals("existing-hash", existingAdmin.getPasswordHash());
        verify(facilityRepository, never()).save(any(Facility.class));
        verify(passwordEncoder, times(2)).encode(anyString());
    }

    @Test
    void doesNotAddPresetsToAnUnrelatedFacility() throws Exception {
        Facility facility = new Facility("Customer Facility", FacilityType.PRIVATE, null, 120);
        User existingAdmin = new User(facility, "admin", "existing-hash", UserRole.ADMIN, "Customer Admin", null);
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(existingAdmin));
        when(userRepository.findByUsername("entry_staff_001")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("exit_staff_001")).thenReturn(Optional.empty());

        initializer.run(new DefaultApplicationArguments());

        verify(userRepository, never()).save(any(User.class));
        verify(facilityRepository, never()).save(any(Facility.class));
        verify(passwordEncoder, never()).encode(anyString());
    }
}
