package com.parkassist.auth.service;

import com.parkassist.auth.entity.PasswordResetToken;
import com.parkassist.auth.entity.User;
import com.parkassist.auth.repository.PasswordResetTokenRepository;
import com.parkassist.auth.repository.UserRepository;
import com.parkassist.common.exception.InvalidTokenException;
import com.parkassist.common.exception.ResourceNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

@Service
public class PasswordResetService {

    private final PasswordResetTokenRepository resetTokenRepository;
    private final UserRepository userRepository;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom secureRandom = new SecureRandom();

    public PasswordResetService(
            PasswordResetTokenRepository resetTokenRepository,
            UserRepository userRepository,
            RefreshTokenService refreshTokenService,
            PasswordEncoder passwordEncoder
    ) {
        this.resetTokenRepository = resetTokenRepository;
        this.userRepository = userRepository;
        this.refreshTokenService = refreshTokenService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public String requestReset(String username) {
        User user = userRepository.findByUsername(username)
                .filter(User::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("No active account found with username: " + username));

        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        String tokenHash = hashToken(rawToken);

        PasswordResetToken entity = new PasswordResetToken(
                user,
                tokenHash,
                Instant.now().plus(Duration.ofMinutes(15))
        );
        resetTokenRepository.saveAndFlush(entity);
        return rawToken;
    }

    @Transactional
    public void confirmReset(String rawToken, String newPassword, String confirmPassword) {
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 100) {
            throw new IllegalArgumentException("Password must be between 8 and 100 characters");
        }
        if (!newPassword.matches("^(?=.*[A-Za-z])(?=.*\\d).*$")) {
            throw new IllegalArgumentException("Password must contain at least one letter and one number");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new IllegalArgumentException("New password and confirm password do not match");
        }

        String tokenHash = hashToken(rawToken);
        PasswordResetToken entity = resetTokenRepository.findByTokenHashAndUsedFalse(tokenHash)
                .orElseThrow(() -> new InvalidTokenException("Invalid or already used password reset token"));

        if (entity.isExpired()) {
            throw new InvalidTokenException("Password reset token has expired");
        }

        User user = entity.getUser();
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.saveAndFlush(user);

        entity.markUsed();
        resetTokenRepository.saveAndFlush(entity);

        // Revoke all refresh tokens for this user
        refreshTokenService.revokeAllForUser(user.getId());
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
