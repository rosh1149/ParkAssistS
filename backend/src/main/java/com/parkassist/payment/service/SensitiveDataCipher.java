package com.parkassist.payment.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM encryption for sensitive values stored at rest (bank account numbers).
 *
 * <p>The key comes from {@code app.data-encryption-key} (PARKASSIST_DATA_KEY, base64 of 32 bytes) when set,
 * otherwise it is derived from the JWT secret with a purpose-specific label. Set a dedicated data key before
 * rotating the JWT secret, or previously stored values can no longer be decrypted.
 */
@Component
public class SensitiveDataCipher {
    private static final String PREFIX = "v1:";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public SensitiveDataCipher(@Value("${app.data-encryption-key:}") String dataKey,
                               @Value("${app.jwt.secret:}") String jwtSecret) {
        try {
            byte[] material;
            if (dataKey != null && !dataKey.isBlank()) {
                material = Base64.getDecoder().decode(dataKey.trim());
                if (material.length != 32) throw new IllegalStateException("PARKASSIST_DATA_KEY must be 32 bytes, base64-encoded");
            } else {
                material = MessageDigest.getInstance("SHA-256")
                        .digest(("parkassist:data-encryption:v1:" + jwtSecret).getBytes(StandardCharsets.UTF_8));
            }
            this.key = new SecretKeySpec(material, "AES");
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to initialise data encryption", exception);
        }
    }

    public String encrypt(String plaintext) {
        if (plaintext == null) return null;
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return PREFIX + Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array());
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to encrypt value", exception);
        }
    }

    /** Returns null when the value cannot be decrypted (e.g. the key was rotated). */
    public String decrypt(String stored) {
        if (stored == null || !stored.startsWith(PREFIX)) return null;
        try {
            byte[] data = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, data, 0, IV_BYTES));
            return new String(cipher.doFinal(data, IV_BYTES, data.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            return null;
        }
    }
}
