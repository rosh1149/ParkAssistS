package com.parkassist.auth.service;

import com.parkassist.auth.dto.AuthenticatedUserResponse;
import com.parkassist.auth.dto.LoginResponse;
import com.parkassist.auth.entity.RefreshToken;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.RefreshTokenRepository;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.InvalidTokenException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

@Service
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final JwtEncoder jwtEncoder;
    private final Duration tokenLifetime;
    private final Duration refreshLifetime;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            UserRepository userRepository,
            JwtEncoder jwtEncoder,
            @Value("${app.jwt.expiration:PT15M}") Duration tokenLifetime,
            @Value("${app.jwt.refresh-expiration:P7D}") Duration refreshLifetime
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.userRepository = userRepository;
        this.jwtEncoder = jwtEncoder;
        this.tokenLifetime = tokenLifetime;
        this.refreshLifetime = refreshLifetime;
    }

    @Transactional
    public String createRefreshToken(User user) {
        byte[] randomBytes = new byte[48];
        secureRandom.nextBytes(randomBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        String tokenHash = hashToken(rawToken);

        RefreshToken entity = new RefreshToken(
                user,
                user.getFacility(),
                tokenHash,
                Instant.now().plus(refreshLifetime)
        );
        refreshTokenRepository.saveAndFlush(entity);
        return rawToken;
    }

    @Transactional
    public LoginResponse refresh(String rawRefreshToken) {
        String tokenHash = hashToken(rawRefreshToken);
        RefreshToken entity = refreshTokenRepository.findByTokenHashAndRevokedFalse(tokenHash)
                .orElseThrow(() -> new InvalidTokenException("Invalid or revoked refresh token"));

        if (entity.isExpired()) {
            entity.revoke();
            throw new InvalidTokenException("Refresh token has expired");
        }

        User user = entity.getUser();
        if (!user.isActive()) {
            entity.revoke();
            throw new InvalidTokenException("User account is inactive");
        }

        // Rotate refresh token
        entity.revoke();
        String newRefreshToken = createRefreshToken(user);

        // Generate new access token
        Instant now = Instant.now();
        String jti = UUID.randomUUID().toString();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id(jti)
                .issuer("parkassist")
                .issuedAt(now)
                .expiresAt(now.plus(tokenLifetime))
                .subject(user.getUsername())
                .claim("userId", user.getId().toString())
                .claim("facilityId", user.getFacility().getId().toString())
                .claim("role", user.getRole().name())
                .build();
        String newAccessToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        return new LoginResponse(
                newAccessToken,
                newRefreshToken,
                new AuthenticatedUserResponse(user.getId(), user.getRole(), user.getFacility().getId())
        );
    }

    @Transactional
    public void revokeAllForUser(UUID userId) {
        refreshTokenRepository.revokeAllByUserId(userId);
    }

    private String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm missing", e);
        }
    }
}
