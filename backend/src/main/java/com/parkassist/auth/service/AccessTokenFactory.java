package com.parkassist.auth.service;

import com.parkassist.auth.entity.User;
import com.parkassist.facility.entity.Facility;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Builds signed access tokens. Facility-scoped tokens carry the active facility; platform tokens carry none. */
@Component
public class AccessTokenFactory {
    private final JwtEncoder jwtEncoder;
    private final Duration tokenLifetime;

    public AccessTokenFactory(JwtEncoder jwtEncoder, @Value("${app.jwt.expiration:PT15M}") Duration tokenLifetime) {
        this.jwtEncoder = jwtEncoder;
        this.tokenLifetime = tokenLifetime;
    }

    public String create(User user, Facility activeFacility) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .issuer("parkassist")
                .issuedAt(now)
                .expiresAt(now.plus(tokenLifetime))
                .subject(user.getUsername())
                .claim("userId", user.getId().toString())
                .claim("role", user.getRole().name());
        if (activeFacility != null) claims.claim("facilityId", activeFacility.getId().toString());
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build())).getTokenValue();
    }
}
