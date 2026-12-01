package com.parkassist.platform.service;

import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Loads the signed-in platform administrator. Platform services never act without one. */
@Component
public class PlatformActorResolver {
    private final UserRepository userRepository;

    public PlatformActorResolver(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User resolve(Jwt jwt) {
        User user = userRepository.findById(UUID.fromString(jwt.getClaimAsString("userId")))
                .orElseThrow(() -> new AccessDeniedException("Unknown user"));
        if (user.getRole() != UserRole.SUPER_ADMIN || !user.isActive()) {
            throw new AccessDeniedException("Platform administrator access required");
        }
        return user;
    }
}
