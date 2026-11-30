package com.parkassist.auth.service;

import com.parkassist.auth.dto.AuthenticatedUserResponse;
import com.parkassist.auth.dto.CaptchaChallenge;
import com.parkassist.auth.dto.LoginRequest;
import com.parkassist.auth.dto.LoginResponse;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.entity.UserRole;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.CaptchaRequiredException;
import com.parkassist.common.exception.InvalidCredentialsException;
import com.parkassist.common.exception.RateLimitExceededException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthenticationService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final Duration tokenLifetime;
    private final LoginRateLimiterService rateLimiterService;
    private final RefreshTokenService refreshTokenService;
    private final MfaService mfaService;

    public AuthenticationService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            LoginRateLimiterService rateLimiterService,
            RefreshTokenService refreshTokenService,
            MfaService mfaService,
            @Value("${app.jwt.expiration:PT15M}") Duration tokenLifetime
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.rateLimiterService = rateLimiterService;
        this.refreshTokenService = refreshTokenService;
        this.mfaService = mfaService;
        this.tokenLifetime = tokenLifetime;
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        String username = request.username().trim();

        // 1. Check rate limit lockout
        if (rateLimiterService.isLockedOut(username)) {
            long remainingMins = rateLimiterService.getRemainingLockoutMinutes(username);
            throw new RateLimitExceededException(
                    "Account is temporarily locked due to repeated failed login attempts. Please try again after " + remainingMins + " minute(s) or reset your password."
            );
        }

        // 2. Check if CAPTCHA is required before validating credentials
        if (rateLimiterService.isCaptchaRequired(username)) {
            if (request.captchaId() == null || request.captchaAnswer() == null ||
                    !rateLimiterService.validateCaptcha(request.captchaId(), request.captchaAnswer())) {
                rateLimiterService.recordFailedAttempt(username);
                CaptchaChallenge challenge = rateLimiterService.generateCaptcha(username);
                throw new CaptchaRequiredException(
                        "Security verification required due to multiple failed login attempts. Please solve the challenge.",
                        challenge
                );
            }
        }

        // 3. Authenticate user
        Optional<User> userOpt = userRepository.findByUsername(username)
                .filter(User::isActive)
                .filter(candidate -> passwordEncoder.matches(request.password(), candidate.getPasswordHash()));

        if (userOpt.isEmpty()) {
            rateLimiterService.recordFailedAttempt(username);
            boolean captchaNow = rateLimiterService.isCaptchaRequired(username);
            CaptchaChallenge challenge = captchaNow ? rateLimiterService.generateCaptcha(username) : null;
            if (captchaNow) {
                throw new CaptchaRequiredException(
                        "Invalid username or password. Please solve the security verification challenge.",
                        challenge
                );
            }
            throw new InvalidCredentialsException();
        }

        User user = userOpt.get();
        rateLimiterService.resetAttempts(username);

        // 4. Multi-Factor Authentication check for Admins
        if (user.getRole() == UserRole.ADMIN && user.isMfaEnabled()) {
            String mfaToken = mfaService.createMfaSession(user);
            return LoginResponse.mfaRequired(mfaToken);
        }

        return issueTokens(user);
    }

    @Transactional
    public LoginResponse completeMfaLogin(User user) {
        return issueTokens(user);
    }

    private LoginResponse issueTokens(User user) {
        Instant now = Instant.now();
        user.setLastLoginAt(now);
        userRepository.saveAndFlush(user);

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

        String accessToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        String refreshToken = refreshTokenService.createRefreshToken(user);

        return new LoginResponse(
                accessToken,
                refreshToken,
                new AuthenticatedUserResponse(user.getId(), user.getRole(), user.getFacility().getId())
        );
    }
}
