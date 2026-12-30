package com.dawn.common.core.crypto;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM envelope encryption helper for secrets stored at rest (JWKS private keys, TOTP secrets).
 * Ciphertext format: {@code v1:<base64(iv[12] || ciphertext+tag[16])>}.
 */
@Component
@Slf4j
public class SecretEnvelope {

    private static final String PREFIX = "v1:";
    private static final String CIPHER_ALGO = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey masterKey;
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public SecretEnvelope(
            @Value("${app.crypto.master-key:}") String configuredMasterKey,
            @Value("${dawn.app.jwtSecret:}") String jwtSecretFallback,
            Environment environment) {
        if (configuredMasterKey != null && !configuredMasterKey.isBlank()) {
            this.masterKey = decodeOrDerive(configuredMasterKey.trim());
        } else if (environment != null && environment.acceptsProfiles(Profiles.of("local", "dev", "test"))) {
            log.warn("app.crypto.master-key is not set; deriving dev/local AES-256 key from JWT secret.");
            this.masterKey = deriveFromString(jwtSecretFallback == null || jwtSecretFallback.isBlank()
                    ? "cineplex-local-dev-envelope-key"
                    : jwtSecretFallback);
        } else {
            throw new IllegalStateException("app.crypto.master-key must be configured outside local/dev/test profiles");
        }
    }

    public SecretEnvelope(byte[] rawKey32Bytes) {
        if (rawKey32Bytes == null || rawKey32Bytes.length != 32) {
            throw new IllegalArgumentException("Master key must be exactly 32 bytes for AES-256-GCM");
        }
        this.masterKey = new SecretKeySpec(rawKey32Bytes, "AES");
    }

    public String encrypt(String plaintext) {
        if (plaintext == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(CIPHER_ALGO);
            cipher.init(Cipher.ENCRYPT_MODE, masterKey, new GCMParameterSpec(TAG_BITS, iv));
            byte[] cipherText = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + cipherText.length);
            buffer.put(iv);
            buffer.put(cipherText);
            return PREFIX + Base64.getEncoder().encodeToString(buffer.array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-256-GCM encryption failed", e);
        }
    }

    public String decrypt(String encrypted) {
        if (encrypted == null) {
            return null;
        }
        if (!encrypted.startsWith(PREFIX)) {
            throw new IllegalArgumentException("Unsupported SecretEnvelope ciphertext format");
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(encrypted.substring(PREFIX.length()));
            if (decoded.length <= IV_LENGTH) {
                throw new IllegalArgumentException("Ciphertext payload too short");
            }
            ByteBuffer buffer = ByteBuffer.wrap(decoded);
            byte[] iv = new byte[IV_LENGTH];
            buffer.get(iv);
            byte[] cipherText = new byte[buffer.remaining()];
            buffer.get(cipherText);

            Cipher cipher = Cipher.getInstance(CIPHER_ALGO);
            cipher.init(Cipher.DECRYPT_MODE, masterKey, new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-256-GCM decryption failed", e);
        }
    }

    private SecretKey decodeOrDerive(String raw) {
        try {
            byte[] decoded = Base64.getDecoder().decode(raw);
            if (decoded.length == 32) {
                return new SecretKeySpec(decoded, "AES");
            }
        } catch (IllegalArgumentException ignored) {
            // Fall through to SHA-256 key derivation.
        }
        return deriveFromString(raw);
    }

    private SecretKey deriveFromString(String secret) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(digest, "AES");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
